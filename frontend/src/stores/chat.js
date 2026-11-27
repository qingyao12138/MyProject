import { defineStore } from 'pinia'
import { computed, reactive, ref, watch } from 'vue'
import { askStream, deleteSession as deleteSessionApi, getChatHistory, getSession, renameSession as renameSessionApi } from '../api/chat'
import { getMyAnswerFeedback } from '../api/feedback'

// 当前会话标识：刷新页面后要能接着上一轮往下问，否则每次刷新都会开新会话，
// 表现就是「明明刚说过，它却完全不记得」。
const SESSION_KEY = 'rag.currentSessionId'

// 思考档位：off / low / medium / high。跟着人走而不是跟着会话走，
// 换会话时不用重新选一次
const THINK_KEY = 'rag.thinkLevel'

function readStoredThink() {
  try {
    const saved = localStorage.getItem(THINK_KEY)
    // 首次进来默认"关"：RAG 答案由检索资料约束，长思考只增加等待（测评 QUA-01
    // 实测平均 65s）。与服务端 rag.model.think-level 保持一致，避免界面显示
    // "关"而实际跑"低"。需要深度推理时用户可以手动切换。
    return ['off', 'low', 'medium', 'high'].includes(saved) ? saved : 'off'
  } catch {
    return 'off'
  }
}

function readStoredSession() {
  try {
    return localStorage.getItem(SESSION_KEY) || null
  } catch {
    return null
  }
}

// 会话状态：当前对话的问答、侧栏会话列表
export const useChatStore = defineStore('chat', () => {
  // { role: 'user' | 'ai', content, sources, streaming, error }
  const messages = ref([])
  const currentSessionId = ref(readStoredSession())
  const currentTitle = ref('')
  const history = ref([]) // 原始问答记录，一条一轮
  const historyLoading = ref(false)

  /**
   * 正在进行的生成，key = sessionId（meta 事件返回真实 id 前是 tmp-*）。
   *
   * value.messages 保存的是【当前视图数组的引用】——切走时视图换一个新数组，
   * 旧数组留在这里继续被 SSE 填充，切回时把引用还回来，内容一点不少。
   * 这就是「生成中切走再切回」不丢会话的全部机制。
   *
   * 生成结束后 entry 从表里移除：落库记录会出现在 history，侧栏不再需要乐观项。
   */
  const liveGenerations = reactive(new Map())

  // 视图是否正在生成：只看「与当前视图同数组的活跃 entry」。
  // 其他会话在后台生成不影响这里——用户可以边等 A 会话边在 B 会话提问。
  const sending = computed(() => {
    for (const entry of liveGenerations.values()) {
      if (!entry.done && entry.controller && entry.messages === messages.value) return true
    }
    return false
  })

  /**
   * 思考档位（本轮生效）。空值/off 表示不思考。
   * 默认 off：本地 9B 开思考后首字要等 20~30 秒，多数提问用不上。
   */
  const thinkLevel = ref(readStoredThink())

  /**
   * 切换档位并落本地。不用 watch 跟副作用：
   * 刷新后要能记住上次的选择，而 watch 在这里是否触发过一次很容易被改坏
   * （切换后马上刷新就丢），写成显式方法最不容易出问题。
   */
  function setThinkLevel(value) {
    const next = ['off', 'low', 'medium', 'high'].includes(value) ? value : 'off'
    thinkLevel.value = next
    try {
      localStorage.setItem(THINK_KEY, next)
    } catch {
      // 隐私模式下写不进去，忽略即可，仅影响下次打开时的默认值
    }
  }

  /**
   * 元数据过滤（年份/来源）：跨轮持久，直到用户在筛选面板里清除。
   * null 字段表示该维度不限
   */
  const retrievalFilters = ref({ yearFrom: null, yearTo: null, source: null })

  /** 有任何一项设置时返回过滤对象，全空返回 null（后端走零开销原路径） */
  function activeFilters(overrides) {
    const f = { ...retrievalFilters.value, ...(overrides || {}) }
    const hasAny = f.yearFrom != null || f.yearTo != null || (f.source && f.source.trim())
    return hasAny ? f : null
  }

  /** 一句话描述过滤条件，用于消息气泡上的标签 */
  function describeFilters(filters) {
    const f = activeFilters(filters)
    if (!f) return null
    const parts = []
    if (f.yearFrom != null && f.yearTo != null && f.yearFrom === f.yearTo) parts.push(`${f.yearFrom}年`)
    else {
      if (f.yearFrom != null) parts.push(`${f.yearFrom}年起`)
      if (f.yearTo != null) parts.push(`${f.yearTo}年止`)
    }
    if (f.source && f.source.trim()) parts.push(f.source.trim())
    return parts.join(' · ')
  }

  /** 找到与当前视图绑定的活跃生成（停止生成、切会话恢复都用它） */
  function entryOfView() {
    for (const entry of liveGenerations.values()) {
      if (!entry.done && entry.messages === messages.value) return entry
    }
    return null
  }

  // 会话标识落本地，刷新或误关标签页后还能接着问
  watch(currentSessionId, (value) => {
    try {
      if (value) localStorage.setItem(SESSION_KEY, value)
      else localStorage.removeItem(SESSION_KEY)
    } catch {
      // 隐私模式下 localStorage 不可写，退化为仅当前页面内有效
    }
  })

  const hasMessages = computed(() => messages.value.length > 0)

  /**
   * 后台完成信号：用户切到别的页面时答案生成完，需要有人告诉他。
   * 这里只负责"记一笔"，要不要弹提示、怎么弹由布局层决定（它才知道当前路由）。
   */
  const pendingReply = ref(null)

  function clearPendingReply() {
    pendingReply.value = null
  }

  /**
   * 把一条一轮的记录聚合成会话：同一 sessionId 的多轮只出现一次，标题取最新一轮
   * history 按时间倒序返回，因此首次遇到的就是该会话的最新一轮
   */
  const sessions = computed(() => {
    const map = new Map()
    history.value.forEach((record) => {
      const key = record.sessionId || `legacy-${record.id}`
      const existing = map.get(key)
      if (existing) {
        existing.turns += 1
      } else {
        map.set(key, {
          sessionId: key,
          id: record.id,
          // 用户改过名就用自定义标题，没改过才用问题原文
          title: record.sessionTitle || record.question,
          time: record.createTime,
          turns: 1
        })
      }
    })
    // 乐观插入：提问还没落库（回答在生成中）也要立刻出现在侧栏，
    // 否则「切走再切回」看起来像会话丢了。history 里已有同名会话的
    // （该会话的第二轮生成中）不重复插入，只打 pending 标记。
    for (const entry of liveGenerations.values()) {
      if (entry.done) continue
      if (!map.has(entry.key)) {
        map.set(entry.key, {
          sessionId: entry.key,
          id: null,
          title: entry.question,
          time: entry.startedAt,
          turns: 0,
          pending: true
        })
      }
    }
    const list = [...map.values()]
    // 生成中的标记统一补上（含 history 里已有但当前轮在生成的）
    for (const item of list) {
      const entry = liveGenerations.get(item.sessionId)
      if (entry && !entry.done) item.pending = true
    }
    return list
  })

  // 按 今天 / 昨天 / 更早 分组，和主流 AI 界面一致
  const groupedHistory = computed(() => {
    const groups = [
      { label: '今天', items: [] },
      { label: '昨天', items: [] },
      { label: '更早', items: [] }
    ]
    const startOfToday = new Date()
    startOfToday.setHours(0, 0, 0, 0)
    const startOfYesterday = new Date(startOfToday.getTime() - 86400000)

    sessions.value.forEach((item) => {
      const time = item.time ? new Date(item.time) : null
      if (!time) {
        groups[2].items.push(item)
      } else if (time >= startOfToday) {
        groups[0].items.push(item)
      } else if (time >= startOfYesterday) {
        groups[1].items.push(item)
      } else {
        groups[2].items.push(item)
      }
    })

    return groups.filter((group) => group.items.length > 0)
  })

  function newChat() {
    // 刻意不调 stop()：切走时正在生成的会话要继续在后台跑（与常见 chat 一致）。
    // 它的 messages 数组引用已经登记在 liveGenerations 里，流照常填充；
    // 这里只是把视图换成一个空数组，当前会话的内容留在原处，随时切回。
    // 真正需要停止生成的是「停止生成」按钮和删除会话。
    messages.value = []
    currentSessionId.value = null
    currentTitle.value = ''
  }

  // 历史记录里的 sources 只是逗号分隔的文档名，没有原文
  function parseSources(sources) {
    if (!sources) return []
    return String(sources)
      .split(/[,，;；|]/)
      .map((name) => name.trim())
      .filter(Boolean)
      .map((name) => ({ documentName: name }))
  }

  /** 打开某个会话，载入它的全部轮次 */
  async function openSession(sessionId) {
    // 消息已在该会话里就不重复拉；刷新后 messages 为空，要允许用同一个 id 重新载入
    if (!sessionId || (sessionId === currentSessionId.value && messages.value.length)) return
    // 该会话正在后台生成：直接把它的消息数组换回视图（同一引用，SSE 继续往里写），
    // 不走 history 接口——那里还没有它的记录
    const live = liveGenerations.get(sessionId)
    if (live && !live.done) {
      messages.value = live.messages
      currentSessionId.value = sessionId
      currentTitle.value = live.question
      return
    }
    // 切走当前会话时**不中断**它的生成：entry 引用在 liveGenerations 里，继续后台跑
    try {
      const res = await getSession(sessionId)
      const records = res.data || []
      currentSessionId.value = sessionId
      currentTitle.value = records.length ? records[records.length - 1].question : ''
      messages.value = records.flatMap((record) => [
        { role: 'user', content: record.question },
        {
          role: 'ai',
          content: record.answer,
          sources: parseSources(record.sources),
          id: record.id
        }
      ])
      restoreRatings()
    } catch (error) {
      console.error('加载会话失败', error)
    }
  }

  /**
   * 恢复「我评过哪些回答」。
   *
   * 不恢复的话，看过历史评价的用户切回来会看到两个空按钮，以为自己没评过，
   * 再点一次就是重复提交。接口失败不影响浏览，静默忽略即可。
   */
  async function restoreRatings() {
    const ids = messages.value.filter((m) => m.role === 'ai' && m.id).map((m) => m.id)
    if (!ids.length) return
    try {
      const res = await getMyAnswerFeedback(ids)
      const ratings = res.data || {}
      messages.value.forEach((m) => {
        if (m.role === 'ai' && m.id && ratings[m.id]) m.rating = ratings[m.id]
      })
    } catch (error) {
      console.debug('恢复评价状态失败（不影响使用）', error)
    }
  }

  /** 问答：先插入占位消息，随 SSE 增量填充 */
  async function send(question, filters, replaceHistoryId) {
    // 只拦「当前视图」的并发：别的会话在后台生成不碍着这里发新消息
    if (entryOfView()) return
    const text = String(question || '').trim()
    if (!text) return

    messages.value.push({ role: 'user', content: text })
    // 过滤条件挂在用户消息上，气泡里显示「已筛选」标签，让这轮答案的范围一目了然
    const filterDesc = describeFilters(filters)
    // 档位在入列时就写死到这条消息上：靠 SSE 回调再补的话，
    // 一旦 meta 事件丢包或者顺序变化，这个标签就永远不出现
    messages.value.push({
      role: 'ai',
      content: '',
      // 原问题存在 ai 消息上：拒答后「提交给部门解答」需要它，历史消息回看时
      // 也要能对这条拒答发起提交（不能用全局输入框里的最新文本）
      question: text,
      sources: [],
      streaming: true,
      filterDesc,
      thinkLevel: thinkLevel.value,
      // 思考过程面板：一有思考增量就自动展开，出答案后保持展开（用户能直接看到推理），
      // 想看正文了再点标题收起
      thinkOpen: true
    })
    const aiMessage = messages.value[messages.value.length - 1]
    if (!currentTitle.value) currentTitle.value = text

    // 登记成"进行中的会话"：提问立刻出现在侧栏；切走后 SSE 继续填充这里的数组
    const entry = reactive({
      key: currentSessionId.value || `tmp-${Date.now()}`,
      messages: messages.value, // 引用：视图切走后旧数组在这里继续被填充
      aiMessage,
      question: text,
      controller: null,
      done: false,
      startedAt: new Date().toISOString()
    })
    liveGenerations.set(entry.key, entry)

    entry.controller = askStream({
      question: text,
      sessionId: currentSessionId.value,
      replaceHistoryId,
      filters: activeFilters(filters),
      // 本轮档位跟着请求走：切了开关立刻生效，不用刷页面。
      // 必须原样传（包括 'off'）——传 null 等于"没指定"，后端会回落到配置的 low，
      // 界面上选了"关"却在思考，是最容易踩的一个坑
      thinkLevel: thinkLevel.value,
      onMeta: (meta) => {
        // 新会话第一次拿到后端分配的真实 id：把 entry 从 tmp key 迁移过去，
        // 侧栏乐观项、切回恢复都以真实 id 为准
        if (entry.key !== meta.sessionId) {
          liveGenerations.delete(entry.key)
          entry.key = meta.sessionId
          liveGenerations.set(entry.key, entry)
        }
        currentSessionId.value = meta.sessionId
        aiMessage.sources = meta.sources || []
        aiMessage.refused = !!meta.refused
        // 记下这轮用的档位，气泡上可以标「思考中」「深度推理」之类的来源
        aiMessage.thinkLevel = thinkLevel.value
        // 意图与导航条目在生成前就确定了：办事类问题不经过模型，直接返回结构化步骤
        aiMessage.intent = meta.intent
        aiMessage.navigation = meta.navigation || null
        aiMessage.suggestedDepartmentId = meta.suggestedDepartmentId || null
        aiMessage.suggestedDepartmentName = meta.suggestedDepartmentName || null
      },
      // 本地思考模式：思考增量只进thinkText，永不写进答案（thinkText 也不落库，
      // 后端历史里没有这段内容，刷新后消失——思考过程属于"现场演示"而不是答案的一部分）
      onThinking: (thought) => {
        if (!thought) return
        aiMessage.thinkText = (aiMessage.thinkText || '') + thought
        aiMessage.thinkChars = aiMessage.thinkText.length
      },
      onDelta: (delta) => {
        aiMessage.content += delta
      },
      onDone: async (result) => {
        aiMessage.streaming = false
        if (result.answer) aiMessage.content = result.answer
        aiMessage.sources = result.sources || aiMessage.sources
        aiMessage.id = result.id
        aiMessage.refused = !!result.refused
        // 命中查询缓存时后端不会重新生成，标注出来避免用户以为是刚算的
        aiMessage.cached = !!result.cached
        aiMessage.citation = result.citation || null
        aiMessage.intent = result.intent || aiMessage.intent
        aiMessage.navigation = result.navigation || aiMessage.navigation
        aiMessage.suggestedDepartmentId = result.suggestedDepartmentId || null
        aiMessage.suggestedDepartmentName = result.suggestedDepartmentName || null
        currentSessionId.value = result.sessionId
        // 生成结束：乐观项完成使命——落库记录已进 history，侧栏由真实数据接管
        entry.done = true
        liveGenerations.delete(entry.key)
        // 有正文才算"新回答"：拒答和空回答不值得把人从别的页面叫回来
        if (result.answer && result.answer.trim()) {
          pendingReply.value = {
            sessionId: result.sessionId,
            question: text,
            at: Date.now()
          }
        }
        await fetchHistory()
      },
      onError: (error) => {
        aiMessage.streaming = false
        // 失败同样清理：错误信息已写进气泡，不留乐观项悬在侧栏
        entry.done = true
        liveGenerations.delete(entry.key)
        if (error.aborted) {
          aiMessage.stopped = true
          if (!aiMessage.content) aiMessage.content = '已停止生成。'
          return
        }
        aiMessage.error = true
        if (!aiMessage.content) {
          aiMessage.content = error.message || '这次没能取到答案，请稍后再试。'
        }
      }
    })
  }

  /** 停止生成：只停当前视图正在跑的这一条，其他会话的后台生成不受影响 */
  function stop() {
    const entry = entryOfView()
    if (entry?.controller) {
      entry.controller.abort()
      // 清理由 onError({aborted}) 分支完成
    }
  }

  async function fetchHistory(size = 60, keyword = '') {
    historyLoading.value = true
    try {
      const res = await getChatHistory(1, size, keyword)
      history.value = res.data || []
    } catch (error) {
      console.error('获取历史记录失败', error)
    } finally {
      historyLoading.value = false
    }
  }

  /** 重命名会话：成功后同步本地缓存，不必整页刷新 */
  async function renameSession(sessionId, title) {
    await renameSessionApi(sessionId, title)
    history.value = history.value.map((record) =>
      record.sessionId === sessionId ? { ...record, sessionTitle: title } : record
    )
    if (currentSessionId.value === sessionId) {
      currentTitle.value = title
    }
  }

  /** 删除会话：本地先移除该会话的全部轮次，再回后端删 */
  async function removeSession(sessionId) {
    const removed = await deleteSessionApi(sessionId)
    history.value = history.value.filter((record) => record.sessionId !== sessionId)
    // 该会话正在生成：删会话意味着这轮回答也没了去处，先停掉再清乐观项，
    // 否则侧栏会残留一个指向已删会话的「生成中」项，完成时还会报错
    const entry = liveGenerations.get(sessionId)
    if (entry && !entry.done) {
      entry.done = true
      entry.controller?.abort()
      liveGenerations.delete(sessionId)
    }
    if (currentSessionId.value === sessionId) {
      newChat()
    }
    return removed
  }

  return {
    messages,
    currentSessionId,
    currentTitle,
    history,
    sessions,
    historyLoading,
    sending,
    // 状态必须一起导出：只导出 setThinkLevel 而不导出 thinkLevel，
    // 模板里 store.thinkLevel 恒为 undefined，分段控件的高亮永远匹配不上，
    // 表现就是"点了没反应"——状态其实变了（请求体里是对的），但界面看不出来
    thinkLevel,
    // 同理：retrievalFilters 漏导出时，筛选面板里 `store.retrievalFilters.yearFrom`
    // 直接抛 Cannot read properties of undefined，面板打不开（2026-11-25 修复）
    retrievalFilters,
    hasMessages,
    pendingReply,
    clearPendingReply,
    groupedHistory,
    newChat,
    openSession,
    fetchHistory,
    renameSession,
    removeSession,
    send,
    stop,
    setThinkLevel,
    parseSources
  }
})
