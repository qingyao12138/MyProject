<template>
  <div class="chat">
    <div ref="threadRef" class="thread">
      <!-- 空状态：一句招呼 + 可直接点的示例 -->
      <div v-if="!store.messages.length" class="welcome">
        <h2>有什么可以帮你？</h2>
        <p class="welcome-sub">
          问奖学金、补办卡、办事流程都行。回答先检索校内文档，再组织成话，并标出依据段落。
        </p>

        <div class="suggest">
          <button
            v-for="q in examples"
            :key="q"
            type="button"
            class="suggest-card"
            @click="send(q)"
          >
            <span>{{ q }}</span>
            <el-icon :size="12" class="suggest-arrow"><TopRight /></el-icon>
          </button>
        </div>
      </div>

      <!-- 对话 -->
      <div v-else class="turns">
        <div
          v-for="(msg, i) in store.messages"
          :key="i"
          class="turn"
          :class="msg.role === 'user' ? 'is-user' : 'is-ai'"
        >
          <template v-if="msg.role === 'user'">
            <div class="user-bubble">{{ msg.content }}</div>
          </template>

          <template v-else>
            <div class="ai-head">
              <span class="ai-mark">知</span>
              <span class="ai-name">{{ msg.streaming && !msg.content ? (msg.thinkChars ? '正在推理' : '正在检索知识库') : '校园知问' }}</span>
              <!-- 这轮开了思考：标出来，方便对比同一问题的两种答法 -->
              <span v-if="msg.thinkLevel && msg.thinkLevel !== 'off'" class="ai-think-tag">
                {{ thinkLabelOf(msg.thinkLevel) }}
              </span>
            </div>

            <div class="ai-body">
              <!-- 思考过程：照主流 agent 的做法摊开原文 + 可折叠。
                   开思考时正文要等推理结束才吐字，这十几秒到两分钟里只有骨架会让人以为卡死，
                   把推理过程实时铺出来，等待就有了内容可看 -->
              <div
                v-if="msg.thinkText"
                class="think-box"
                :class="{ 'is-live': msg.streaming && !msg.content }"
              >
                <button type="button" class="think-head" @click="toggleThink(msg)">
                  <el-icon :size="11" class="think-caret" :class="{ 'is-open': msg.thinkOpen }">
                    <ArrowRight />
                  </el-icon>
                  <span class="think-title">{{ msg.streaming && !msg.content ? '正在思考' : '思考过程' }}</span>
                  <span class="think-meta">
                    {{ msg.streaming && !msg.content ? `已思考 ${msg.thinkChars} 字` : `共 ${msg.thinkChars} 字` }}
                  </span>
                  <span class="think-toggle">{{ msg.thinkOpen ? '收起' : '展开' }}</span>
                </button>
                <div v-show="msg.thinkOpen" class="think-body" :ref="(el) => setThinkBody(i, el)">
                  <span class="think-text">{{ msg.thinkText }}</span>
                </div>
              </div>

              <!-- 还没吐出第一个字、也没有思考内容可看：骨架 -->
              <div v-if="msg.streaming && !msg.content && !msg.thinkText" class="skeleton">
                <span></span>
                <span></span>
                <span></span>
              </div>

              <template v-else>
                <!-- 办事意图：直接给结构化卡片，比让模型复述步骤更准 -->
                <div v-if="msg.navigation" class="nav-card">
                  <div class="nav-head">
                    <span class="nav-badge">办事导航</span>
                    <span class="nav-title">{{ msg.navigation.title }}</span>
                  </div>

                  <div v-if="msg.navigation.department || msg.navigation.contact" class="nav-facts">
                    <div v-if="msg.navigation.department" class="nav-fact">
                      <span class="nav-k">办理单位</span>
                      <span class="nav-v">{{ msg.navigation.department }}</span>
                    </div>
                    <div v-if="msg.navigation.contact" class="nav-fact">
                      <span class="nav-k">咨询方式</span>
                      <span class="nav-v">{{ msg.navigation.contact }}</span>
                    </div>
                  </div>

                  <div v-if="msg.navigation.steps" class="nav-block">
                    <span class="nav-k">办理步骤</span>
                    <p class="nav-steps">{{ msg.navigation.steps }}</p>
                  </div>

                  <div v-if="msg.navigation.materials" class="nav-block">
                    <span class="nav-k">所需材料</span>
                    <p class="nav-steps">{{ msg.navigation.materials }}</p>
                  </div>

                  <router-link :to="{ path: '/navigation', query: { id: msg.navigation.id } }" class="nav-link">
                    在办事导航中打开
                    <el-icon :size="11"><ArrowRight /></el-icon>
                  </router-link>
                </div>

                <div v-else class="md" :class="{ 'is-typing': msg.streaming }" v-html="renderMarkdown(msg.content)"></div>

                <p v-if="msg.refused" class="refused-note">
                  这条没有命中知识库，回答是在提示你换个问法，不代表校内没有相关规定。
                </p>

                <!-- 拒答后的部门流转入口：学生可把问题提交给相关部门解答，
                     回答会入知识库，之后同样的问题系统直接能答 -->
                <div v-if="msg.refused && !msg.streaming && msg.id" class="pending-box">
                  <template v-if="!msg.pendingDone">
                    <p class="pending-title">
                      没找到答案？提交给相关部门解答
                      <span v-if="msg.suggestedDepartmentName" class="pending-suggest">
                        （检索线索提示可能是「{{ msg.suggestedDepartmentName }}」）
                      </span>
                    </p>
                    <div class="pending-row">
                      <el-select
                        v-model="msg.pendingDeptId"
                        size="small"
                        clearable
                        placeholder="选择部门（不确定就交给学校统一处理）"
                        style="width: 280px"
                        @visible-change="(v) => v && loadDepartments()"
                      >
                        <el-option
                          v-for="d in departments"
                          :key="d.id"
                          :value="d.id"
                          :label="d.id === msg.suggestedDepartmentId ? d.name + '（建议）' : d.name" />
                      </el-select>
                      <el-button
                        size="small"
                        type="primary"
                        :loading="!!msg.pendingSubmitting"
                        @click="submitToDept(msg)">提交</el-button>
                    </div>
                    <p class="pending-hint">
                      不选部门会进入公共池，由学校统一分配。提交后可在「部门答疑」看到进展。
                    </p>
                  </template>
                  <p v-else class="pending-done">✓ {{ msg.pendingMessage || '已提交，等待部门解答' }}</p>
                </div>

                <!-- 这轮带了元数据筛选：告诉用户答案范围只来自筛选后的资料 -->
                <p v-if="msg.filterDesc" class="filter-note">
                  <el-icon :size="11"><Filter /></el-icon>
                  本条只在「{{ msg.filterDesc }}」的资料中检索
                </p>

                <p v-if="msg.cached" class="cache-note">
                  <el-icon :size="11"><Clock /></el-icon>
                  同样的问题刚才问过，这条直接复用了上次的依据和回答。
                </p>

                <!-- 引用校验不通过时提示核对，不阻断回答 -->
                <p
                  v-if="msg.citation && msg.citation.grounded === false && msg.citation.unsupported.length"
                  class="ground-note"
                >
                  <el-icon :size="11"><Warning /></el-icon>
                  有 {{ msg.citation.unsupported.length }} 处说法没能在下面的依据里找到对应原文，建议点开核对。
                </p>

                <div v-if="msg.sources && msg.sources.length" class="cites">
                  <span class="cites-label">
                    <el-icon :size="11"><Document /></el-icon>
                    依据
                  </span>
                  <button
                    v-for="entry in visibleCites(msg, i)"
                    :key="entry.ref"
                    type="button"
                    class="cite"
                    :class="{ 'is-idle': !entry.cited }"
                    :title="citeHint(entry, msg)"
                    @click="openSource(entry.source, entry.ref - 1)"
                  >
                    <span class="cite-idx">[{{ entry.ref }}]</span>
                    <span class="cite-name">{{ displayDocName(entry.source.documentName) }}</span>
                    <em v-if="entry.source.similarity != null" class="cite-sim">
                      {{ Math.round(entry.source.similarity * 100) }}%
                    </em>
                    <!-- 原文链接：跳官网原页面。stopPropagation 避免同时打开出处抽屉 -->
                    <em
                      v-if="entry.source.sourceUrl"
                      class="cite-link"
                      title="查看官网原文"
                      @click.stop="openOriginal(entry.source)"
                    ><el-icon :size="11"><Link /></el-icon></em>
                  </button>
                  <!-- 一条答案引用二十几个文档时，全铺开会变成一堵墙。
                       先给前几条，其余折起来 -->
                  <button
                    v-if="msg.sources.length > CITE_LIMIT"
                    type="button"
                    class="cite-more"
                    @click="toggleCites(msg, i)"
                  >
                    {{ isCitesOpen(msg, i) ? '收起' : `另有 ${msg.sources.length - CITE_LIMIT} 条` }}
                  </button>
                </div>

                <div v-if="!msg.streaming" class="ai-actions">
                  <!-- 答案评价：只有落了库的回答才有 id，正在流式或失败的气泡不显示，
                       否则用户点了个"踩"，后端找不到对应记录 -->
                  <template v-if="msg.id">
                    <button
                      type="button"
                      class="act rate"
                      :class="{ 'is-good': msg.rating === 1, 'is-bad': msg.rating === -1 }"
                      :title="msg.rating === 1 ? '已标记有帮助，再点可取消' : '这条回答有帮助'"
                      @click="rate(msg, 1)"
                    >
                      <el-icon :size="12"><Top /></el-icon>
                      {{ msg.rating === 1 ? '已赞' : '有帮助' }}
                    </button>
                    <button
                      type="button"
                      class="act rate"
                      :class="{ 'is-good': msg.rating === 1, 'is-bad': msg.rating === -1 }"
                      :title="msg.rating === -1 ? '已标记没帮助，再点可修改' : '这条回答没解决问题'"
                      @click="rate(msg, -1)"
                    >
                      <el-icon :size="12"><Bottom /></el-icon>
                      {{ msg.rating === -1 ? '已踩' : '没帮助' }}
                    </button>
                  </template>
                  <button type="button" class="act" @click="copyAnswer(msg.content)">
                    <el-icon :size="12"><CopyDocument /></el-icon>
                    复制
                  </button>
                  <button type="button" class="act" title="导出为 Markdown（含依据与原文链接）" @click="exportAnswer(msg, i)">
                    <el-icon :size="12"><Download /></el-icon>
                    导出
                  </button>
                  <template v-if="isLastTurn(i)">
                    <button
                      type="button"
                      class="act"
                      :disabled="store.sending"
                      title="用同一个问题重新生成一版回答（旧回答会被替换）"
                      @click="regenerate(i)"
                    >
                      <el-icon :size="12"><RefreshRight /></el-icon>
                      重新生成
                    </button>
                    <button
                      type="button"
                      class="act"
                      :disabled="store.sending"
                      title="把问题放回输入框，改完再问（旧回答会被替换）"
                      @click="editQuestion(i)"
                    >
                      <el-icon :size="12"><EditPen /></el-icon>
                      修改问题
                    </button>
                  </template>
                  <router-link to="/feedback" class="act">
                    <el-icon :size="12"><Warning /></el-icon>
                    反馈问题
                  </router-link>
                  <span v-if="msg.stopped" class="act-note">已停止</span>
                </div>
              </template>
            </div>
          </template>
        </div>
      </div>
    </div>

    <!-- 输入区 -->
    <div class="composer-wrap">
      <div class="composer" :class="{ 'is-focus': focused }">
        <el-input
          v-model="inputText"
          type="textarea"
          :autosize="{ minRows: 1, maxRows: 6 }"
          resize="none"
          :disabled="store.sending"
          placeholder="问点什么，或者接着上面的回答继续追问…"
          @focus="focused = true"
          @blur="focused = false"
          @keydown.enter.exact.prevent="send()"
        />

        <div class="composer-bar">
          <div class="filter-area">
            <el-popover v-model:visible="showFilter" placement="top-start" :width="340" trigger="click">
              <template #reference>
                <button
                  type="button"
                  class="filter-btn"
                  :class="{ 'is-active': filterActive }"
                  @click="showFilter = !showFilter"
                >
                  <el-icon :size="12"><Filter /></el-icon>
                  <span>{{ filterActive ? filterSummary : '筛选' }}</span>
                </button>
              </template>
              <div class="filter-panel">
                <div class="filter-row">
                  <span class="filter-label">发布年份</span>
                  <div class="filter-year">
                    <el-select v-model="store.retrievalFilters.yearFrom" placeholder="不限" size="small" clearable>
                      <el-option v-for="y in yearOptions" :key="y" :label="y + '年'" :value="y" />
                    </el-select>
                    <span class="filter-sep">至</span>
                    <el-select v-model="store.retrievalFilters.yearTo" placeholder="不限" size="small" clearable>
                      <el-option v-for="y in yearOptions" :key="y" :label="y + '年'" :value="y" />
                    </el-select>
                  </div>
                </div>
                <div class="filter-row">
                  <span class="filter-label">资料来源</span>
                  <el-select v-model="store.retrievalFilters.source" placeholder="不限" size="small" clearable class="filter-source">
                    <el-option v-for="s in sourceOptions" :key="s" :label="s" :value="s" />
                  </el-select>
                </div>
                <div class="filter-foot">
                  <span class="filter-tip">仅检索符合条件且标注了发布时间的资料</span>
                  <button type="button" class="filter-clear" @click="clearFilters">清除</button>
                </div>
              </div>
            </el-popover>

            <!-- 思考开关：只对本地模型有效，改的是"这一轮要不要先推理再作答"。
                 做成内联分段而不是弹层：档位只有四个，直接铺开比点两下更省事，
                 也免得弹层定位在输入框上方时被挡住。
                 选中态只靠按钮高亮，切换时用一条提示把档位和预计耗时念出来（见 pickThink） -->
            <div class="think-seg">
              <el-icon :size="12" class="think-seg-icon" :class="{ 'is-on': store.thinkLevel !== 'off' }">
                <MagicStick />
              </el-icon>
              <span class="think-seg-label">思考</span>
              <button
                v-for="opt in thinkOptions"
                :key="opt.value"
                type="button"
                class="think-seg-btn"
                :class="{ 'is-active': store.thinkLevel === opt.value }"
                :title="`${opt.desc}（${opt.time}）`"
                :aria-pressed="store.thinkLevel === opt.value"
                @click="pickThink(opt.value)"
              >
                {{ opt.short }}
              </button>
            </div>
          </div>
          <span class="composer-hint">Enter 发送 · Shift + Enter 换行</span>
          <button
            v-if="store.sending"
            type="button"
            class="send-btn is-stop"
            aria-label="停止生成"
            @click="store.stop()"
          >
            <el-icon :size="13"><VideoPause /></el-icon>
          </button>
          <button
            v-else
            type="button"
            class="send-btn"
            :disabled="!inputText.trim()"
            aria-label="发送"
            @click="send()"
          >
            <el-icon :size="15"><Top /></el-icon>
          </button>
        </div>
      </div>
      <p class="disclaimer">回答由本地模型基于校内知识库生成，重要事项请以学校正式文件为准。</p>
    </div>

    <!-- 出处原文 -->
    <el-drawer v-model="sourceDrawer" direction="rtl" size="540px" :with-header="false" class="src-drawer">
      <div v-if="activeSource" class="src-panel">
        <button type="button" class="src-close" aria-label="关闭" @click="sourceDrawer = false">
          <el-icon :size="13"><Close /></el-icon>
        </button>
        <p class="src-eyebrow">依据原文</p>
        <h3 class="src-title">{{ displayDocName(activeSource.documentName) }}</h3>
        <a
          v-if="activeSource.sourceUrl"
          class="src-origin"
          :href="activeSource.sourceUrl"
          target="_blank"
          rel="noopener"
        >
          查看官网原文 ↗
        </a>
        <div v-if="hasSourceFacts(activeSource)" class="src-facts">
          <!-- 学生只需要知道「哪一页、第几处引用」；三种分数收进「检索细节」，
               答辩要讲混合检索时再点开，默认不占视线 -->
          <p class="src-line">
            <!-- 只有解析器真的给出页码时才显示。历史数据里全是写死的 1，
                 显示「第 1 页」等于撒谎 -->
            <span v-if="activeSource.pageNum">第 {{ activeSource.pageNum }} 页</span>
            <span v-if="activeSource.citeOrder">第 {{ activeSource.citeOrder }} 处被引用</span>
          </p>
          <details
            v-if="activeSource.chunkId || activeSource.similarity != null || activeSource.keywordScore != null || activeSource.rerankScore != null"
            class="src-scores"
          >
            <summary>检索细节</summary>
            <div class="src-scores-body">
              <span v-if="activeSource.chunkId">块 #{{ activeSource.chunkId }}</span>
              <span v-if="activeSource.similarity != null">
                语义 {{ (activeSource.similarity * 100).toFixed(1) }}%
              </span>
              <span v-if="activeSource.keywordScore != null">
                关键词 {{ (activeSource.keywordScore * 100).toFixed(1) }}%
              </span>
              <span v-if="activeSource.rerankScore != null">
                重排 {{ (activeSource.rerankScore * 100).toFixed(1) }}%
              </span>
            </div>
          </details>
        </div>
        <div v-if="activeFull" class="src-tip">完整原文 · 黄色高亮为命中的切片</div>
        <div v-if="activeFull || activeSource.content" class="src-text">
          <template v-if="activeFull">{{ activeFull.before }}<mark class="src-hl">{{ activeFull.hit }}</mark>{{ activeFull.after }}</template>
          <template v-else>{{ activeSource.content }}</template>
        </div>
        <!-- 历史记录只存了引用片段，原文没跟着存。这种情况给一句话说明，
             不要用空框子冒充"原文区" -->
        <p v-else class="src-empty">这条引用来自历史记录，原文未随记录保存。可在知识库中打开原文档查看。</p>
      </div>
    </el-drawer>

    <!-- 差评原因：多选一步，是因为"没帮助"三个字对改进毫无信息量。
         归因不同，后续动作完全不同——资料缺失要补文档，内容有误要改资料，
         回答太慢要调档位，混在一起就只是句抱怨 -->
    <el-dialog v-model="rateDialogVisible" title="这条回答哪里没帮上忙？" width="440">
      <div class="rate-reasons">
        <button
          v-for="reason in rateReasons"
          :key="reason"
          type="button"
          class="rate-reason"
          :class="{ 'is-picked': rateForm.reason === reason }"
          @click="rateForm.reason = reason"
        >
          {{ reason }}
        </button>
      </div>
      <el-input
        v-model="rateForm.comment"
        type="textarea"
        :rows="3"
        maxlength="200"
        show-word-limit
        placeholder="补充说明（选填）：比如你认为正确的答案是什么，或哪一句引用不对"
        class="rate-comment"
      />
      <template #footer>
        <el-button @click="rateDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="rateSubmitting" @click="submitRate">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { TopRight, Top, Bottom, Document, CopyDocument, Warning, VideoPause, Close, ArrowRight, Clock, Filter, MagicStick, Link, RefreshRight, EditPen, Download } from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import { useChatStore } from '../../stores/chat'
import { submitAnswerFeedback } from '../../api/feedback'
import { getDepartments } from '../../api/department'
import { submitPendingQuestion } from '../../api/pending'

const md = new MarkdownIt()

const store = useChatStore()
const route = useRoute()
const router = useRouter()

const threadRef = ref()
const inputText = ref('')
const focused = ref(false)
const sourceDrawer = ref(false)
const activeSource = ref(null)

/**
 * 整篇原文 + 命中切片的三段拆分：后端把全文和 matchStart/matchEnd 一起算好了，
 * 前端只负责切三段渲染，中间那段就是高亮。历史记录没存原文时返回 null，退回旧展示。
 */
const activeFull = computed(() => {
  const s = activeSource.value
  if (!s || !s.fullText || s.matchStart == null || s.matchEnd == null || s.matchEnd <= s.matchStart) return null
  return {
    before: s.fullText.slice(0, s.matchStart),
    hit: s.fullText.slice(s.matchStart, s.matchEnd),
    after: s.fullText.slice(s.matchEnd)
  }
})

const examples = [
  '奖学金什么时候申请？需要哪些材料？',
  '补办校园卡要带什么？',
  '图书馆开放时间和借阅规则',
  '助学金的申请条件是什么？'
]

function renderMarkdown(text) {
  return md.render(text || '')
}

/** 编辑重问时暂存旧记录 ID：等用户改完点发送，新答案落库后再由后端删旧记录 */
const pendingReplaceId = ref(null)

/**
 * 输入草稿保护：401 过期、误触刷新、切页面都别把写到一半的问题弄丢。
 * 只存在本地，不含任何隐私——用户在输入框里写的就是他要发出去的内容。
 */
const DRAFT_KEY = 'chat-draft'

function saveDraft() {
  try {
    if (inputText.value.trim()) {
      localStorage.setItem(DRAFT_KEY, inputText.value)
    } else {
      localStorage.removeItem(DRAFT_KEY)
    }
  } catch (e) {
    // 无痕模式禁用 localStorage，静默放弃草稿，不影响正常使用
  }
}

function restoreDraft() {
  try {
    const saved = localStorage.getItem(DRAFT_KEY)
    if (saved && !inputText.value) {
      inputText.value = saved
    }
  } catch (e) {
    /* 同上 */
  }
}

function send(text) {
  const question = (text || inputText.value).trim()
  if (!question || store.sending) return

  inputText.value = ''
  saveDraft()
  // 新对话不该再带着旧会话的 URL 参数
  if (route.query.s) router.replace('/chat')

  const replaceId = pendingReplaceId.value
  pendingReplaceId.value = null
  store.send(question, undefined, replaceId)
  nextTick(() => scrollToBottom(true))
}

/**
 * 只有最后一轮才能重新生成/改问：
 * 替换的是"最后一条回答"，对中间轮次操作会让后面的上下文全部错位。
 */
function isLastTurn(index) {
  return index === store.messages.length - 1 && store.messages[index - 1]?.role === 'user'
}

/* ---- 部门答疑：拒答问题的提交 ---- */
const departments = ref([])
const deptLoaded = ref(false)

/** 懒加载部门下拉：进对话页不发请求，第一次点开下拉才拉 */
async function loadDepartments() {
  if (deptLoaded.value) return
  try {
    const res = await getDepartments()
    departments.value = res.data || []
    deptLoaded.value = true
  } catch (e) {
    // 拦截器已提示；下拉为空不影响其他功能
  }
}

/**
 * 把这条拒答提交给部门（或公共池）。
 * msg.pendingDeptId 为 undefined/null = 不选部门 → 公共池。
 */
async function submitToDept(msg) {
  if (msg.pendingSubmitting) return
  msg.pendingSubmitting = true
  try {
    const res = await submitPendingQuestion({
      question: msg.question,
      sessionId: store.currentSessionId,
      historyId: msg.id,
      suggestedDepartmentId: msg.suggestedDepartmentId || null,
      chosenDepartmentId: msg.pendingDeptId || null
    })
    msg.pendingDone = true
    msg.pendingMessage = res.data?.message || '已提交，等待部门解答'
    ElMessage.success(msg.pendingMessage)
  } catch (e) {
    // 拦截器已提示
  } finally {
    msg.pendingSubmitting = false
  }
}

/** 取最后一轮的问题与记录 ID（重新生成/改问共用） */
function lastTurn() {
  const messages = store.messages
  const aiIndex = messages.length - 1
  const ai = messages[aiIndex]
  const user = messages[aiIndex - 1]
  if (!ai || ai.role !== 'ai' || !user || user.role !== 'user') return null
  return { aiIndex, question: user.content, replaceId: ai.id || null }
}

/** 重新生成：把这一轮从界面移除，用同一个问题再问一次 */
async function regenerate(index) {
  const turn = lastTurn()
  if (!turn || store.sending) return
  store.messages.splice(index - 1, 2)
  store.send(turn.question, undefined, turn.replaceId)
  nextTick(() => scrollToBottom(true))
}

/** 修改问题：问题回填输入框，这一轮从界面移除，改完发送时替换旧记录 */
function editQuestion(index) {
  const turn = lastTurn()
  if (!turn || store.sending) return
  store.messages.splice(index - 1, 2)
  inputText.value = turn.question
  pendingReplaceId.value = turn.replaceId
  nextTick(() => {
    document.querySelector('.composer textarea')?.focus()
  })
}

/* ---- 元数据筛选 ---- */
const showFilter = ref(false)

/**
 * 思考档位选项。耗时是端到端实测（含检索），之所以给区间而不是固定值：
 * 同一个档位下思考长度取决于题目，实测 9B 在校区题想 1900 字、校训题 2600 字，
 * 但也有题目想 1.2 万字、跑满 95 秒。开之前得让人有心理准备。
 */
const thinkOptions = [
  { value: 'off', short: '关', label: '关闭', time: '5~15 秒', desc: '直接作答，日常提问够用' },
  { value: 'low', short: '低', label: '轻度', time: '30~95 秒', desc: '先核对资料再答，多数演示够用' },
  { value: 'medium', short: '中', label: '中度', time: '50~120 秒', desc: '多想几步，适合对比、汇总类问题' },
  { value: 'high', short: '高', label: '深度', time: '1~3 分钟', desc: '反复推敲，个别题可能更久' }
]

/**
 * 切换档位。 * <p>
 * 为什么要弹一条提示：这个分段控件本身只有四五个 12px 的小字，点的又是输入框角落，
 * 选中态一旦因为样式没生效或者眼睛没落到那儿，用户完全不知道自己刚选了什么——
 * 现场被问到过"点了没反应"。所以除了按钮高亮，再补一句右下角提示，
 * 把"现在是什么档、大概要等多久"直接念出来，不依赖任何视觉细节。
 */
function pickThink(value) {
  const opt = thinkOptions.find((o) => o.value === value)
  if (store.thinkLevel === value) {
    ElMessage({ message: `当前已经是「${opt.label}」，本轮无需等待 ${opt.time}`, type: 'info', duration: 1500 })
    return
  }
  store.setThinkLevel(value)
  ElMessage({
    message: value === 'off'
      ? '已关闭思考：直接作答，通常 5~15 秒'
      : `已切换到「${opt.label}」：会先推理再作答，约 ${opt.time}`,
    type: 'success',
    duration: 2000
  })
}

/** 气泡上的档位标签文案 */
function thinkLabelOf(level) {
  const hit = thinkOptions.find((o) => o.value === level)
  return hit ? `思考 · ${hit.label}` : ''
}

// ---- 思考过程面板 ----
// v-for 里的 ref 拿不到单个元素，用 index 存一张元素表，供流式时自动滚到底
const thinkBodyEls = {}

function setThinkBody(i, el) {
  if (el) thinkBodyEls[i] = el
}

function toggleThink(msg) {
  msg.thinkOpen = !msg.thinkOpen
  if (!msg.thinkOpen) return
  // 展开后要等布局算完才拿得到真实的 scrollHeight，nextTick 里再等一帧才准
  nextTick(() => {
    requestAnimationFrame(() => {
      const i = store.messages.indexOf(msg)
      const el = thinkBodyEls[i]
      if (el) el.scrollTop = el.scrollHeight
      scrollToBottom()
    })
  })
}

// 思考增量一直在追加：跟到末尾，否则用户看到的是几秒前的开头。
// 整页也要跟着往下走——面板在长高，不滚的话最新一行会被输入框压住
watch(
  () => store.messages[store.messages.length - 1]?.thinkChars,
  async () => {
    await nextTick()
    const el = thinkBodyEls[store.messages.length - 1]
    if (el) el.scrollTop = el.scrollHeight
    scrollToBottom()
  }
)

// 年份选项：2018 年到明年，覆盖库里 2020-2027 的实际分布并留有余量
const nowYear = new Date().getFullYear()
const yearOptions = Array.from({ length: nowYear - 2018 + 2 }, (_, i) => 2018 + i)

// 来源选项：与 documents.source 的实际取值对齐（入库渠道）
const sourceOptions = ['官网抓取', '官网补抓', '教务处', '微信导入', '学院官网', '权威站点', '用户上传']

function clearFilters() {
  store.retrievalFilters = { yearFrom: null, yearTo: null, source: null }
}

const filterActive = computed(() => {
  const f = store.retrievalFilters
  return f.yearFrom != null || f.yearTo != null || !!(f.source && f.source.trim())
})

const filterSummary = computed(() => {
  const parts = []
  const f = store.retrievalFilters
  if (f.yearFrom != null && f.yearTo != null && f.yearFrom === f.yearTo) parts.push(`${f.yearFrom}年`)
  else {
    if (f.yearFrom != null) parts.push(`${f.yearFrom}年起`)
    if (f.yearTo != null) parts.push(`${f.yearTo}年止`)
  }
  if (f.source && f.source.trim()) parts.push(f.source.trim())
  return parts.join(' · ')
})

function scrollToBottom(force = false) {
  const el = threadRef.value
  if (!el) return
  const nearBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 140
  if (force || nearBottom) {
    el.scrollTop = el.scrollHeight
  }
}

/**
 * 展示用的文档名：去掉扩展名，以及爬虫入库时拼的「_文章ID」「_日期」尾巴。
 *
 * 形如「关于清缴毕业生欠费的通知_19751.txt」「xxx_2650601356_1.md」
 * 「2019-03-05_2019」，后面那串数字是 CMS 的文章 ID 或日期，只作内部溯源；
 * 对读者是无意义的噪音。库里的 filename 保持原样——溯源能力不能因为好看就丢。
 *
 * 注意有些文件是双扩展名（`..._2410.htm.txt`，抓取时又补了一次），
 * 所以扩展名要一次剥干净，不能只 replace 一次。
 */
const DOC_EXT = /(\.[a-z0-9]{2,5})+$/i
const DOC_ID_TAIL = /_[0-9a-z]{6,}_[0-9]+$|_[0-9]{4,}$/i
function displayDocName(name) {
  if (!name) return '未知文档'
  const noExt = name.replace(DOC_EXT, '')
  return DOC_ID_TAIL.test(noExt) ? noExt.replace(DOC_ID_TAIL, '') : noExt
}

/** 抽屉里有没有「页码 / 引用序 / 检索分数」可展示；全是空就不画那条分隔线 */
function hasSourceFacts(source) {
  if (!source) return false
  return Boolean(
    source.pageNum ||
      source.citeOrder ||
      source.chunkId ||
      source.similarity != null ||
      source.keywordScore != null ||
      source.rerankScore != null
  )
}

function openSource(source, index) {
  activeSource.value = { ...source, index: index + 1 }
  sourceDrawer.value = true
  // 打开抽屉后把视口滚到命中的切片处，读者不用在长文档里自己找
  nextTick(() => {
    document.querySelector('.src-panel .src-hl')?.scrollIntoView({ block: 'center' })
  })
}

/**
 * 依据列表的展示顺序：按答案里第一次被引用的先后排，没被引用的排到最后。
 *
 * 只改展示顺序、不改编号：后端返回的数组下标就是答案里 [n] 的编号来源，
 * 这里重排数组会让正文里的 [3] 指到另一篇文档上。所以每项都带上原始 ref 号。
 */
function orderedSources(list, streaming) {
  if (!Array.isArray(list) || !list.length) return []
  // 生成中还没有答案，历史记录只存了文档名，这两种情况都没有引用信息，按原顺序全亮
  const hasCitations = !streaming && list.some((s) => s && s.citeOrder != null)
  return list
    .map((source, index) => ({
      source,
      ref: index + 1,
      cited: hasCitations ? source.citeOrder != null : true,
      order: source.citeOrder == null ? Number.MAX_SAFE_INTEGER : source.citeOrder
    }))
    .sort((a, b) => a.order - b.order || a.ref - b.ref)
}

/** 一条答案先展示几条依据，其余折起来 */
const CITE_LIMIT = 6
/** 展开状态按消息记：历史消息用 id，流式/临时消息退回下标 */
const openCites = ref(new Set())

function citeKey(msg, i) {
  return msg.id != null ? `id:${msg.id}` : `i:${i}`
}

function isCitesOpen(msg, i) {
  return openCites.value.has(citeKey(msg, i))
}

function toggleCites(msg, i) {
  const key = citeKey(msg, i)
  const next = new Set(openCites.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  openCites.value = next
}

function visibleCites(msg, i) {
  const list = orderedSources(msg.sources, msg.streaming)
  return isCitesOpen(msg, i) ? list : list.slice(0, CITE_LIMIT)
}

function citeHint(entry, msg) {
  // 标签上的文档名会被省略号截断，完整名字放进悬停提示
  const name = displayDocName(entry.source.documentName)
  const action = entry.source.content
    ? entry.cited
      ? '回答引用了这段资料，点击查看原文'
      : '检索到但回答未引用，点击查看原文'
    : msg.streaming
      ? '正在生成，引用情况以最终答案为准'
      : '历史记录未保存原文'
  return `${name}\n${action}`
}

/** 新标签页打开官网原文。链接缺失时静默忽略——按钮根本不该出现在那种来源上 */
function openOriginal(source) {
  if (source.sourceUrl) window.open(source.sourceUrl, '_blank', 'noopener')
}

/**
 * 导出这一轮问答为 Markdown。
 * <p>
 * 带上依据与原文链接：学生常常是要把答案转给同学或辅导员，
 * 只导答案正文会丢掉"这句话出自哪份文件"，转发后就无法核实。
 */
function exportAnswer(msg, index) {
  const question = store.messages[index - 1]?.role === 'user'
    ? store.messages[index - 1].content
    : ''
  const lines = []
  if (question) {
    lines.push('# ' + question, '')
  }
  lines.push(msg.content || '', '', '---', '', '## 依据')
  const sources = msg.sources || []
  if (sources.length) {
    sources.forEach((source, i) => {
      const name = displayDocName(source.documentName)
      const url = source.sourceUrl ? ' — ' + source.sourceUrl : ''
      lines.push(`${i + 1}. ${name}${url}`)
    })
  } else {
    lines.push('（本轮回答没有可列出的依据）')
  }
  lines.push('', `导出时间：${new Date().toLocaleString('zh-CN')}`, '来源：校园知问 · 咸阳师范学院智能问答系统')

  const blob = new Blob([lines.join('\n')], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  const safeTitle = (question || '问答').slice(0, 24).replace(/[\\/:*?"<>|\s]+/g, '_')
  link.href = url
  link.download = `校园知问_${safeTitle}.md`
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  // 不 revoke 的话 blob 一直占内存，导出几份大答案就能看出增长
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

async function copyAnswer(content) {
  try {
    await navigator.clipboard.writeText(content)
    ElMessage.success('已复制')
  } catch (error) {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}

// ---------------- 答案评价 ----------------

const rateDialogVisible = ref(false)
const rateSubmitting = ref(false)
const rateTarget = ref(null)
const rateReasons = ['答非所问', '资料缺失', '内容有误', '引用不准', '回答太慢', '其他']
const rateForm = reactive({ reason: '资料缺失', comment: '' })

/**
 * 点赞 / 踩。
 *
 * 好评一键提交（点一下就应该有反馈，多问一步反而让人放弃）；
 * 差评才弹原因，因为"哪里不对"直接决定后续是补文档还是调 prompt。
 */
async function rate(msg, value) {
  if (value === 1) {
    if (msg.rating === 1) {
      ElMessage.info('这条已经标记过有帮助了')
      return
    }
    await sendRate(msg, { rating: 1 })
    return
  }

  // 已经踩过就带出原来的原因，改主意时不用重新选一遍
  rateTarget.value = msg
  rateForm.reason = msg.rateReason || '资料缺失'
  rateForm.comment = msg.rateComment || ''
  rateDialogVisible.value = true
}

function submitRate() {
  if (!rateTarget.value) return
  sendRate(rateTarget.value, {
    rating: -1,
    reason: rateForm.reason,
    comment: rateForm.comment
  })
}

async function sendRate(msg, payload) {
  if (rateSubmitting.value) return
  rateSubmitting.value = true
  // 先记下旧值：失败要还原，不能让界面显示"已评价"但后端没落库
  const before = { rating: msg.rating, reason: msg.rateReason, comment: msg.rateComment }
  try {
    await submitAnswerFeedback({
      historyId: msg.id,
      thinkLevel: msg.thinkLevel,
      cached: !!msg.cached,
      ...payload
    })
    msg.rating = payload.rating
    msg.rateReason = payload.reason || null
    msg.rateComment = payload.comment || null
    rateDialogVisible.value = false
    ElMessage.success(payload.rating === 1 ? '感谢反馈，已记为有帮助' : '已记录，会用于改进知识库')
  } catch (error) {
    msg.rating = before.rating
    msg.rateReason = before.reason
    msg.rateComment = before.comment
    ElMessage.error(error?.message || '提交失败，请稍后再试')
  } finally {
    rateSubmitting.value = false
  }
}

// 侧栏点会话：按 URL 的 s 参数载入
function syncFromQuery() {
  const sessionId = route.query.s
  if (!sessionId) return
  if (String(store.currentSessionId) === String(sessionId)) return
  store.openSession(sessionId).then(() => {
    nextTick(() => {
      if (threadRef.value) threadRef.value.scrollTop = 0
    })
  })
}

// 流式输出时跟着滚动
watch(
  () => store.messages.at(-1)?.content,
  () => nextTick(() => scrollToBottom())
)

watch(() => route.query.s, syncFromQuery)
watch(() => store.history.length, syncFromQuery, { immediate: true })

// 刷新页面后不该丢上下文：URL 没带 s、但本地存着上次的会话标识时，把它读回来
onMounted(() => {
  restoreDraft()
  // 从办事导航带过来的问题：预填输入框，由用户决定发不发
  if (route.query.q) {
    inputText.value = String(route.query.q)
    router.replace('/chat')
    nextTick(() => document.querySelector('.composer textarea')?.focus())
  }
  if (route.query.s) return
  const sessionId = store.currentSessionId
  if (sessionId && !store.messages.length) {
    store.openSession(sessionId)
  }
})

// 边打边存：300ms 防抖，避免每个字符都写一次 localStorage
let draftTimer = null
watch(inputText, () => {
  clearTimeout(draftTimer)
  draftTimer = setTimeout(saveDraft, 300)
})
</script>

<style scoped>
.chat {
  height: calc(100vh - 76px);
  height: calc(100dvh - 76px);
  display: flex;
  flex-direction: column;
  max-width: 780px;
  margin: 0 auto;
  width: 100%;
}

.thread {
  flex: 1;
  overflow-y: auto;
  padding: 12px 2px 8px;
  display: flex;
  flex-direction: column;
}

/* ---- 空状态 ---- */
.welcome {
  margin: auto 0;
  padding-bottom: 24px;
  animation: rise 0.5s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.welcome h2 {
  font-size: 36px;
  font-weight: 600;
  letter-spacing: -0.02em;
  line-height: 1.25;
}

.welcome-sub {
  margin-top: 12px;
  max-width: 48ch;
  font-size: 13.5px;
  line-height: 1.85;
  color: var(--ink-3);
}

.suggest {
  margin-top: 32px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 9px;
  max-width: 640px;
}

.suggest-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 13px 15px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 12px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: transform 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease, color 0.18s ease;
}

.suggest-card:hover {
  transform: translateY(-2px);
  border-color: #c4dbd2;
  color: var(--ink);
  box-shadow: 0 10px 24px -20px rgba(23, 32, 29, 0.6);
}

.suggest-card:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.suggest-arrow {
  color: #c2cbc5;
  flex: 0 0 auto;
}

.suggest-card:hover .suggest-arrow {
  color: var(--brand);
}

/* ---- 消息 ---- */
.turns {
  padding: 8px 0 4px;
}

.turn {
  margin-bottom: 30px;
  animation: rise 0.35s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.is-user {
  display: flex;
  justify-content: flex-end;
}

.user-bubble {
  max-width: 78%;
  padding: 11px 15px;
  border-radius: 16px 16px 4px 16px;
  background: #eae4d6;
  color: #1d2825;
  font-size: 14px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.ai-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 9px;
}

.ai-mark {
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  border-radius: 7px;
  background: var(--brand-soft);
  border: 1px solid #d5e5df;
  color: var(--brand-deep);
  font-family: var(--font-display);
  font-size: 12px;
  font-weight: 700;
}

.ai-name {
  font-size: 12px;
  color: var(--ink-3);
  letter-spacing: 0.02em;
}

.ai-think-tag {
  margin-left: 6px;
  padding: 1px 7px;
  font-size: 10px;
  color: #2e7a63;
  background: rgba(46, 122, 99, 0.09);
  border-radius: 999px;
}

.ai-body {
  padding-left: 32px;
}

/* markdown */
.md {
  font-size: 14.5px;
  line-height: 1.85;
  color: #2b3733;
  word-break: break-word;
}

.md.is-typing::after {
  content: '';
  display: inline-block;
  width: 6px;
  height: 15px;
  margin-left: 3px;
  vertical-align: -2px;
  background: var(--brand);
  opacity: 0.7;
  animation: blink 1s steps(2, start) infinite;
}

@keyframes blink {
  to {
    visibility: hidden;
  }
}

.md :deep(p) {
  margin: 0 0 10px;
}

.md :deep(p:last-child) {
  margin-bottom: 0;
}

.md :deep(strong) {
  color: var(--ink);
  font-weight: 600;
}

.md :deep(ul),
.md :deep(ol) {
  margin: 8px 0 12px;
  padding-left: 20px;
}

.md :deep(li) {
  margin: 5px 0;
}

.md :deep(li::marker) {
  color: #a9b4ae;
}

.md :deep(h1),
.md :deep(h2),
.md :deep(h3) {
  font-size: 15px;
  margin: 14px 0 7px;
}

.md :deep(h1:first-child),
.md :deep(h2:first-child),
.md :deep(h3:first-child) {
  margin-top: 0;
}

.md :deep(code) {
  font-family: var(--font-mono);
  font-size: 12.5px;
  padding: 1px 5px;
  border-radius: 5px;
  background: #f2efe7;
  color: var(--brand-deep);
}

.md :deep(blockquote) {
  margin: 8px 0;
  padding: 2px 0 2px 12px;
  border-left: 2px solid #d5e5df;
  color: var(--ink-2);
}

.md :deep(a) {
  text-decoration: underline;
  text-underline-offset: 3px;
}

.md :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 10px 0;
  font-size: 13px;
}

.md :deep(th),
.md :deep(td) {
  border: 1px solid var(--line);
  padding: 6px 10px;
  text-align: left;
}

.md :deep(th) {
  background: var(--paper-2);
  font-weight: 500;
}

.refused-note {
  margin-top: 10px;
  font-size: 11.5px;
  line-height: 1.7;
  color: #9a8f78;
}

/* 拒答后的部门流转卡片：要和普通提示区分开，让人一眼看到"还能继续办" */
.pending-box {
  margin-top: 10px;
  padding: 12px 14px;
  border: 1px dashed #cfc4a8;
  border-radius: 10px;
  background: #faf7ef;
}
.pending-title {
  margin: 0 0 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #6b5d3f;
}
.pending-suggest {
  font-weight: 400;
  color: #9a8f78;
}
.pending-row {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}
.pending-hint {
  margin: 8px 0 0;
  font-size: 11.5px;
  color: #9a8f78;
  line-height: 1.6;
}
.pending-done {
  margin: 0;
  font-size: 12.5px;
  color: #4f8a5b;
}

/* 缓存提示：说明这条不是刚生成的，语气要轻，不能像警告 */
.cache-note {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: 10px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  letter-spacing: 0.02em;
  color: #a29b8c;
}

/* 引用校验提示 */
.ground-note {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-top: 10px;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--accent);
}

/* 办事导航卡片 */
.nav-card {
  margin-top: 2px;
  padding: 16px 18px 14px;
  background: var(--paper-2);
  border: 1px solid var(--line);
  border-left: 2px solid var(--brand);
  border-radius: 2px var(--r-sm) var(--r-sm) 2px;
}

.nav-head {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-bottom: 12px;
}

.nav-badge {
  padding: 2px 6px;
  border: 1px solid var(--brand-soft);
  border-radius: 3px;
  background: var(--brand-tint);
  font-family: var(--font-mono);
  font-size: 9.5px;
  letter-spacing: 0.12em;
  color: var(--brand);
}

.nav-title {
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 500;
  color: var(--ink);
}

.nav-facts {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  margin-bottom: 4px;
}

.nav-fact {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.nav-k {
  font-family: var(--font-mono);
  font-size: 9.5px;
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.nav-v {
  font-size: 12.5px;
  color: var(--ink-2);
}

.nav-block {
  display: flex;
  flex-direction: column;
  gap: 3px;
  margin-top: 12px;
}

.nav-steps {
  margin: 0;
  font-size: 13px;
  line-height: 1.85;
  color: var(--ink-2);
  white-space: pre-line;
}

.nav-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: 14px;
  padding-bottom: 1px;
  border-bottom: 1px solid var(--line-strong);
  font-size: 11.5px;
  color: var(--brand);
  text-decoration: none;
  transition: border-color 0.16s ease;
}

.nav-link:hover {
  border-bottom-color: var(--brand);
}

/* 依据 */
.cites {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--line);
}

.cites-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--ink-3);
}

.cite-more {
  height: 22px;
  padding: 0 9px;
  border-radius: 6px;
  border: 1px dashed var(--line-strong);
  background: transparent;
  font-family: inherit;
  font-size: 11.5px;
  color: var(--ink-3);
  cursor: pointer;
  transition: color 0.16s ease, border-color 0.16s ease;
}

.cite-more:hover {
  color: var(--brand);
  border-color: var(--brand);
}

.cite {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 22px;
  max-width: 260px;
  padding: 0 8px;
  border-radius: 6px;
  background: var(--paper-2);
  border: 1px solid var(--line);
  font-family: inherit;
  font-size: 11.5px;
  color: var(--ink-2);
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease, background 0.16s ease;
}

/* 文档名过长时省略，不把一行撑满 */
.cite-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cite:hover {
  border-color: #a6c8bd;
  color: var(--brand-deep);
  background: var(--brand-soft);
}

/* 检索到但答案里没引用的资料：淡化处理，悬停时恢复，避免读者顺着看依据时被带偏 */
.cite.is-idle {
  opacity: 0.5;
}

.cite.is-idle:hover {
  opacity: 1;
}

.cite-idx {
  font-family: var(--font-mono);
  font-size: 10px;
  color: var(--brand);
}

.cite-sim {
  font-family: var(--font-mono);
  font-size: 10px;
  font-style: normal;
  color: #a29b8c;
}

/* 原文链接小图标：悬停时变色提示可点 */
.cite-link {
  display: inline-flex;
  align-items: center;
  font-style: normal;
  color: #a29b8c;
  cursor: pointer;
  transition: color 0.15s ease;
}
.cite-link:hover {
  color: #2f6f4f;
}

/* 抽屉里的官网原文入口 */
.src-origin {
  display: inline-block;
  margin: 6px 0 2px;
  font-size: 12px;
  color: #2f6f4f;
  text-decoration: none;
  border-bottom: 1px dashed rgba(47, 111, 79, 0.5);
}
.src-origin:hover {
  border-bottom-style: solid;
}

/* 操作 */
.ai-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 14px;
  margin-top: 12px;
  opacity: 0;
  transition: opacity 0.18s ease;
}

/* 触屏没有 hover：不常显的话，手机上这排按钮永远看不见 */
@media (hover: none) {
  .ai-actions {
    opacity: 1;
  }
}

.turn.is-ai:hover .ai-actions,
.turn.is-ai:focus-within .ai-actions {
  opacity: 1;
}

.act {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  padding: 0;
  font-family: inherit;
  font-size: 11.5px;
  color: #9aa39d;
  cursor: pointer;
  transition: color 0.16s ease;
}

.act:hover {
  color: var(--brand);
}

.act-note {
  font-family: var(--font-mono);
  font-size: 10.5px;
  color: #b3bbb5;
}

/* 已评价的按钮常亮：操作区平时是 hover 才出现，评价结果不该跟着鼠标一起消失，
   否则用户下次回来分不清"是不是没提交成功" */
.turn.is-ai:has(.rate.is-good) .ai-actions,
.turn.is-ai:has(.rate.is-bad) .ai-actions {
  opacity: 1;
}

.act.rate.is-good {
  color: var(--brand);
  font-weight: 600;
}

.act.rate.is-bad {
  color: #b8563f;
  font-weight: 600;
}

.rate-reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}

.rate-reason {
  border: 1px solid #e3ded2;
  background: #fff;
  border-radius: 999px;
  padding: 5px 13px;
  font-family: inherit;
  font-size: 12.5px;
  color: #5b6660;
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, background 0.15s ease;
}

.rate-reason:hover {
  border-color: #b9cfc4;
  color: #2e5a4a;
}

.rate-reason.is-picked {
  border-color: var(--brand);
  color: var(--brand);
  background: rgba(46, 122, 99, 0.08);
  font-weight: 600;
}

/* 骨架 */
.skeleton {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-width: 420px;
}

.skeleton span {
  height: 10px;
  border-radius: 99px;
  background: linear-gradient(90deg, #efeade 25%, #f7f3ea 37%, #efeade 63%);
  background-size: 400% 100%;
  animation: shimmer 1.4s ease infinite;
}

.skeleton span:nth-child(1) {
  width: 92%;
}

.skeleton span:nth-child(2) {
  width: 78%;
}

.skeleton span:nth-child(3) {
  width: 54%;
}

@keyframes shimmer {
  from {
    background-position: 100% 0;
  }
  to {
    background-position: 0 0;
  }
}

/* 思考进度：比正文低一级，只在骨架阶段出现 */
/* ---- 思考过程面板 ---- */
.think-box {
  margin: 0 0 12px;
  padding-left: 10px;
  border-left: 2px solid rgba(46, 122, 99, 0.22);
}

.think-head {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 0;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  line-height: 1.6;
}

.think-caret {
  color: #9aa8a2;
  transition: transform 0.18s ease;
}

.think-caret.is-open {
  transform: rotate(90deg);
}

.think-title {
  font-weight: 600;
  color: #2e7a63;
  letter-spacing: 0.02em;
}

.think-meta {
  color: #a8a094;
}

.think-toggle {
  color: #b6aea1;
  font-size: 11px;
}

.think-head:hover .think-toggle {
  color: #2e7a63;
}

.think-body {
  max-height: 260px;
  margin-top: 6px;
  padding-right: 8px;
  overflow-y: auto;
  font-size: 12.5px;
  line-height: 1.8;
  color: #6f7c76;
  white-space: pre-wrap;
  word-break: break-word;
  scrollbar-width: thin;
  scrollbar-color: rgba(46, 122, 99, 0.25) transparent;
}

.think-body::-webkit-scrollbar {
  width: 4px;
}

.think-body::-webkit-scrollbar-thumb {
  background: rgba(46, 122, 99, 0.25);
  border-radius: 2px;
}

/* 思考进行中：末尾一个小点闪，表示还在往下想 */
.think-box.is-live .think-text::after {
  content: '';
  display: inline-block;
  width: 5px;
  height: 5px;
  margin-left: 3px;
  vertical-align: 1px;
  border-radius: 50%;
  background: #2e7a63;
  animation: thinkPulse 1.1s ease-in-out infinite;
}

@keyframes thinkPulse {
  0%, 100% { opacity: 0.25; }
  50% { opacity: 1; }
}

/* ---- 输入区 ---- */
.composer-wrap {
  padding-bottom: env(safe-area-inset-bottom, 0);
  flex: 0 0 auto;
  padding-top: 10px;
}

.composer {
  padding: 9px 10px 8px 14px;
  background: var(--surface);
  border: 1px solid var(--line-strong);
  border-radius: 18px;
  box-shadow: 0 14px 40px -32px rgba(23, 32, 29, 0.7);
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.composer.is-focus {
  border-color: #a6c8bd;
  box-shadow: 0 0 0 3px rgba(26, 107, 92, 0.08), 0 14px 40px -32px rgba(23, 32, 29, 0.7);
}

.composer :deep(.el-textarea__inner) {
  box-shadow: none !important;
  background: transparent;
  padding: 5px 2px 2px;
  font-size: 14.5px;
  line-height: 1.7;
  color: var(--ink);
}

.composer :deep(.el-textarea__inner)::placeholder {
  color: #a9b2ac;
}

.composer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 2px;
}

.composer-hint {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.04em;
  color: #b3bbb5;
}

.send-btn {
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  margin-left: auto;
  display: grid;
  place-items: center;
  border: none;
  border-radius: 10px;
  background: var(--brand);
  color: #fff;
  cursor: pointer;
  transition: background 0.16s ease, transform 0.16s ease;
}

.send-btn:hover:not(:disabled) {
  background: var(--brand-deep);
  transform: translateY(-1px);
}

.send-btn:disabled {
  background: #e4e9e6;
  color: #aeb8b2;
  cursor: not-allowed;
}

/* ---- 元数据筛选 ---- */
.filter-area {
  display: flex;
  align-items: center;
}

.filter-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border: 1px solid var(--line);
  background: transparent;
  color: #5b6b64;
  font-size: 12px;
  padding: 4px 10px;
  border-radius: 999px;
  cursor: pointer;
  max-width: 320px;
  transition: color 0.15s, border-color 0.15s, background 0.15s;
}

.filter-btn span {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.filter-btn:hover {
  color: #234a3e;
  border-color: #7ba394;
}

.filter-btn.is-active {
  color: #14443a;
  border-color: #2e7a63;
  background: rgba(46, 122, 99, 0.08);
}

.filter-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 4px 2px;
}

/* ---- 思考档位（内联分段） ---- */
.think-seg {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 4px 2px 8px;
  border: 1px solid var(--line);
  border-radius: 999px;
  transition: border-color 0.15s, background 0.15s;
}

.think-seg:has(.think-seg-btn.is-active:not(:first-child)) {
  border-color: #7ba394;
  background: rgba(46, 122, 99, 0.06);
}

.think-seg-icon {
  color: #8fa39b;
}

/* 档位不是"关"时图标跟着亮起来，一眼能看出当前在思考 */
.think-seg-icon.is-on {
  color: #2e7a63;
}

.think-seg-label {
  font-size: 12px;
  color: #8fa39b;
  margin-right: 3px;
}

/* 当前档位的一句话说明：小字跟在按钮右边，不占地方但把"选了什么"说清楚 */
.think-seg-btn {
  border: none;
  background: transparent;
  color: #7c8b84;
  font-size: 12px;
  line-height: 1;
  padding: 4px 7px;
  border-radius: 999px;
  cursor: pointer;
  transition: color 0.15s, background 0.15s, box-shadow 0.15s;
}

.think-seg-btn:hover {
  color: #234a3e;
  background: rgba(46, 122, 99, 0.08);
}

/* 选中态要"重"：实心绿底 + 白字加粗 + 一点点投影。
   之前只换了底色，12px 的字在输入框角落几乎看不出来，被反馈过"点了没反应" */
.think-seg .think-seg-btn.is-active {
  color: #fff;
  background: #2e7a63;
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(46, 122, 99, 0.35);
}

.think-seg .think-seg-btn.is-active:hover {
  color: #fff;
  background: #276a55;
}

.filter-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.filter-label {
  font-size: 12.5px;
  color: #4b5a53;
  flex: 0 0 56px;
}

.filter-year {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
}

.filter-year :deep(.el-select) {
  flex: 1;
}

.filter-sep {
  font-size: 12px;
  color: #7c8a83;
}

.filter-source {
  flex: 1;
}

.filter-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-top: 1px dashed var(--line);
  padding-top: 10px;
}

.filter-tip {
  font-size: 11px;
  color: #7c8a83;
}

.filter-clear {
  border: none;
  background: transparent;
  color: #b0661f;
  font-size: 12.5px;
  cursor: pointer;
  padding: 2px 4px;
}

.filter-clear:hover {
  text-decoration: underline;
}

/* 消息气泡里标注本轮检索范围 */
.filter-note {
  display: flex;
  align-items: center;
  gap: 5px;
  margin: 10px 0 0;
  font-size: 12px;
  color: #6b7d74;
}

.send-btn.is-stop {
  background: #3c4a45;
}

.send-btn.is-stop:hover {
  background: #2b3733;
}

.send-btn:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.disclaimer {
  margin-top: 9px;
  text-align: center;
  font-size: 10.5px;
  color: #b3bbb5;
}

/* ---- 出处抽屉 ---- */
.src-panel {
  position: relative;
  padding: 6px 4px;
}

.src-close {
  position: absolute;
  top: 0;
  right: 0;
  width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--surface);
  color: var(--ink-3);
  cursor: pointer;
  transition: color 0.16s ease, border-color 0.16s ease;
}

.src-close:hover {
  color: var(--brand);
  border-color: #a6c8bd;
}

.src-eyebrow {
  font-size: 12px;
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.src-title {
  margin-top: 10px;
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--ink);
}

.src-facts {
  margin: 12px 0 18px;
  padding-bottom: 14px;
  border-bottom: 1px dashed var(--line);
}

.src-line {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  font-size: 12.5px;
  color: var(--ink-3);
}

.src-scores {
  margin-top: 8px;
  font-size: 12px;
  color: var(--ink-3);
}

.src-scores summary {
  width: fit-content;
  cursor: pointer;
  color: var(--ink-3);
  list-style: none;
}

.src-scores summary::-webkit-details-marker {
  display: none;
}

.src-scores summary::before {
  content: '＋';
  margin-right: 4px;
  font-size: 11px;
}

.src-scores[open] summary::before {
  content: '－';
}

.src-scores summary:hover {
  color: var(--ink-2);
}

.src-scores-body {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin: 8px 0 0 2px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--paper-2);
}

.src-text {
  white-space: pre-wrap;
  font-size: 13.5px;
  line-height: 2;
  color: #2b3733;
  background: var(--paper-2);
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 16px 18px;
}

.src-empty {
  font-size: 13px;
  line-height: 1.8;
  color: var(--ink-3);
}

/* 整篇原文里命中的切片：暖黄底色 + 左侧描边，与纸面底色区分明显 */
.src-text :deep(.src-hl),
mark.src-hl {
  background: rgba(250, 210, 84, 0.45);
  color: inherit;
  border-radius: 3px;
  padding: 1px 2px;
  box-shadow: inset 3px 0 0 rgba(214, 158, 46, 0.85);
}

.src-tip {
  margin: 0 0 8px;
  font-size: 11.5px;
  color: var(--ink-3);
}

@media (max-width: 900px) {
  .chat {
    height: calc(100vh - 68px);
    height: calc(100dvh - 68px);
  }
  .welcome h2 {
    font-size: 27px;
  }
  .suggest {
    grid-template-columns: 1fr;
    margin-top: 24px;
  }
  .user-bubble {
    max-width: 86%;
  }
  .ai-body {
    padding-left: 0;
  }
  .composer-hint,
  .disclaimer {
    display: none;
  }
}
</style>
