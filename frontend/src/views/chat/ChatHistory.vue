<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">问答历史</h2>
      </div>
      <div class="head-tools">
        <el-input
          v-model="keyword"
          class="search"
          placeholder="搜问题或会话名，回车检索"
          clearable
          @keyup.enter="applySearch"
          @clear="applySearch"
        >
          <template #prefix>
            <el-icon :size="13"><Search /></el-icon>
          </template>
        </el-input>
        <span class="chip">{{ historyList.length }} 条记录</span>
        <button
          v-if="batchMode || historyList.length"
          type="button"
          class="mode-btn"
          :class="{ 'is-on': batchMode }"
          @click="toggleBatchMode"
        >
          <el-icon :size="12">
            <Check v-if="batchMode" />
            <Finished v-else />
          </el-icon>
          {{ batchMode ? '完成' : '批量管理' }}
        </button>
      </div>
    </header>

    <!-- 批量工具条：勾选后才知道能删多少，所以数字放在最显眼的位置 -->
    <Transition name="bar">
      <div v-if="batchMode && historyList.length" class="batch-bar">
        <el-checkbox
          class="batch-all"
          :model-value="allPicked"
          :indeterminate="somePicked"
          :disabled="!pickableCount"
          @change="toggleAll"
        >
          全选本页
        </el-checkbox>

        <span class="batch-count">
          已选 <strong>{{ pickedSessions.length }}</strong> 个会话<span
            v-if="pickedTurns > pickedSessions.length"
          >（{{ pickedTurns }} 轮）</span>
        </span>

        <div class="batch-ops">
          <button type="button" class="text-btn" :disabled="!pickedSessions.length" @click="clearPick">
            清空
          </button>
          <el-button
            type="danger"
            size="small"
            :disabled="!pickedSessions.length"
            :loading="batchDeleting"
            @click="deletePicked"
          >
            删除选中
          </el-button>
        </div>
      </div>
    </Transition>

    <div v-if="historyList.length" ref="listWrap" class="records">
      <article
        v-for="(item, i) in historyList"
        :key="rowKey(item, i)"
        class="record"
        :data-session-id="item.sessionId || ''"
        :class="{
          'is-open': !batchMode && expandedKey === rowKey(item, i),
          'is-picked': batchMode && isPicked(item),
          'is-fresh': freshIds.has(item.id)
        }"
      >
        <button
          type="button"
          class="record-head"
          :class="{ 'is-batch': batchMode }"
          @click="onRowClick(item, i)"
        >
          <span
            v-if="batchMode"
            class="pick"
            :class="{ 'is-on': isPicked(item), 'is-off': !item.sessionId }"
            aria-hidden="true"
          >
            <el-icon v-if="isPicked(item)" :size="10"><Check /></el-icon>
          </span>

          <div class="record-main">
            <div class="record-top">
              <span class="mono record-idx">
                {{ String((currentPage - 1) * pageSize + i + 1).padStart(2, '0') }}
              </span>
              <h3>{{ item.question }}</h3>
            </div>

            <p class="record-answer" :class="{ 'is-clamped': expandedKey !== rowKey(item, i) }">
              {{ item.answer }}
            </p>

            <div class="record-meta">
              <span class="mono record-time">{{ formatTime(item.createTime) }}</span>
              <span v-if="item.sessionTitle" class="chip session-name">
                会话：{{ item.sessionTitle }}
              </span>
              <span v-for="s in splitSources(item.sources)" :key="s" class="chip">{{ s }}</span>
              <span v-if="item.sessionId && !batchMode" class="record-actions">
                <button type="button" class="record-open" @click.stop="openInChat(item)">
                  在对话中打开
                  <el-icon :size="10"><ArrowRight /></el-icon>
                </button>
                <button type="button" class="record-open" @click.stop="renameItem(item)">
                  重命名
                </button>
                <button type="button" class="record-open is-danger" @click.stop="deleteItem(item)">
                  删除会话
                </button>
              </span>
            </div>
          </div>

          <el-icon v-if="!batchMode" class="record-caret" :size="14"><ArrowDown /></el-icon>
        </button>
      </article>
    </div>

    <div v-else class="panel">
      <div v-if="keyword.trim()" class="blank">
        没有匹配「{{ keyword.trim() }}」的记录。
        <button type="button" class="link-btn" @click="clearSearch">清空搜索</button>
      </div>
      <div v-else class="blank">
        还没有问答记录。
        <router-link to="/chat">去提第一个问题</router-link>
      </div>
    </div>

    <div v-if="total > 1" class="pager">
      <el-pagination
        background
        layout="prev, pager, next"
        :total="total * pageSize"
        :page-size="pageSize"
        v-model:current-page="currentPage"
        @current-change="fetchHistory"
      />
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowDown, ArrowRight, Check, Finished, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteSession, deleteSessions, getChatHistory, renameSession } from '../../api/chat'
import { useChatStore } from '../../stores/chat'

const router = useRouter()
const chatStore = useChatStore()

/** 收起动画时长，必须与样式里的 .is-collapsing 保持一致 */
const COLLAPSE_MS = 320

const loading = ref(false)
const historyList = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = 20
const keyword = ref('')
const listWrap = ref(null)

/**
 * 展开的是哪一行，存行 key 而不是下标。
 * 存下标的话，删掉一行后后面所有行整体前移，原本展开的那行会"传给"别人。
 */
const expandedKey = ref('')

/** 批量模式：勾选的单位是会话（删除本来就是按会话删的） */
const batchMode = ref(false)
const picked = ref(new Set())
const batchDeleting = ref(false)
const deleting = ref(false)
/** 删完之后从后面补上来的行，短暂打个标记做淡入 */
const freshIds = ref(new Set())

onMounted(() => {
  fetchHistory()
})

const pickableSessions = computed(
  () => new Set(historyList.value.filter((row) => row.sessionId).map((row) => row.sessionId))
)
const pickableCount = computed(() => pickableSessions.value.size)
const pickedSessions = computed(() =>
  [...new Set(historyList.value.filter((row) => isPicked(row)).map((row) => row.sessionId))]
)
const pickedTurns = computed(() => historyList.value.filter((row) => isPicked(row)).length)
const allPicked = computed(
  () => pickableCount.value > 0 && pickedSessions.value.length === pickableCount.value
)
const somePicked = computed(() => !allPicked.value && pickedSessions.value.length > 0)

async function fetchHistory() {
  loading.value = true
  expandedKey.value = ''
  picked.value = new Set()
  freshIds.value = new Set()
  try {
    const res = await getChatHistory(currentPage.value, pageSize, keyword.value)
    historyList.value = res.data
    // total 存的是"页数"（模板里再乘 pageSize 给分页器）：满页说明后面可能还有，
    // 不满页说明这就是最后一页。写成 page*pageSize 会让 3 条记录也显示 20 页
    total.value =
      res.data.length >= pageSize
        ? currentPage.value * pageSize + 1
        : currentPage.value
  } catch (error) {
    console.error('获取历史记录失败', error)
  } finally {
    loading.value = false
  }
}

function applySearch() {
  // 搜索必然改变结果集，回到第一页，否则会停在"第 3 页但没有结果"的空页上
  currentPage.value = 1
  fetchHistory()
}

function clearSearch() {
  keyword.value = ''
  applySearch()
}

function rowKey(item, i) {
  return item.id != null ? `r${item.id}` : `i${i}`
}

function isPicked(item) {
  return !!item.sessionId && picked.value.has(item.sessionId)
}

function onRowClick(item, i) {
  if (batchMode.value) {
    togglePick(item)
    return
  }
  const key = rowKey(item, i)
  expandedKey.value = expandedKey.value === key ? '' : key
}

/* ---------------- 批量选择 ---------------- */

function toggleBatchMode() {
  batchMode.value = !batchMode.value
  picked.value = new Set()
  // 批量模式下整行点击是勾选，展开态留着会让人分不清自己在点哪个
  if (batchMode.value) expandedKey.value = ''
}

function togglePick(item) {
  if (!item.sessionId) return
  const next = new Set(picked.value)
  if (next.has(item.sessionId)) {
    next.delete(item.sessionId)
  } else {
    next.add(item.sessionId)
  }
  picked.value = next
}

function toggleAll(checked) {
  picked.value = checked ? new Set(pickableSessions.value) : new Set()
}

function clearPick() {
  picked.value = new Set()
}

/* ---------------- 删除 ---------------- */

/** 重命名：弹输入框，预填当前标题（没改过名就是该轮问题） */
async function renameItem(item) {
  try {
    const { value } = await ElMessageBox.prompt('给这个会话起个名字，方便以后找', '重命名会话', {
      inputValue: item.sessionTitle || item.question,
      inputPlaceholder: '例如：转专业流程',
      inputValidator: (v) => {
        if (!v || !v.trim()) return '标题不能为空'
        if (v.trim().length > 60) return '最多 60 个字'
        return true
      },
      confirmButtonText: '保存',
      cancelButtonText: '取消'
    })
    await renameSession(item.sessionId, value.trim())
    // 同一会话的多轮共享标题，本地一起更新，不用整页刷新
    historyList.value = historyList.value.map((row) =>
      row.sessionId === item.sessionId ? { ...row, sessionTitle: value.trim() } : row
    )
    ElMessage.success('已重命名')
  } catch (error) {
    // 用户点取消不算错误
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error('重命名失败，请重试')
    }
  }
}

/** 删除单个会话：连轮次与评价一起删，必须明确告诉用户删多少 */
async function deleteItem(item) {
  if (!item.sessionId || deleting.value) return
  const turns = historyList.value.filter((row) => row.sessionId === item.sessionId).length
  try {
    await ElMessageBox.confirm(
      `将删除该会话的 ${turns} 轮问答及其评价记录，删除后不可恢复。`,
      '删除会话',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
  } catch (error) {
    return
  }

  deleting.value = true
  try {
    await deleteSession(item.sessionId)
    await dropSessions([item.sessionId])
    ElMessage.success('会话已删除')
    await settleAfterDelete()
  } catch (error) {
    // 失败提示由请求拦截器统一弹出，这里不再重复
  } finally {
    deleting.value = false
  }
}

/** 批量删除：一次请求，后端按 user_id 限定范围 */
async function deletePicked() {
  const ids = pickedSessions.value
  if (!ids.length || batchDeleting.value) return
  const turns = pickedTurns.value

  try {
    await ElMessageBox.confirm(
      `将删除选中的 ${ids.length} 个会话（本页 ${turns} 轮问答）。同一会话在其它页的记录会一并删除，删除后不可恢复。`,
      '批量删除',
      {
        type: 'warning',
        confirmButtonText: `删除 ${ids.length} 个会话`,
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger'
      }
    )
  } catch (error) {
    return
  }

  batchDeleting.value = true
  try {
    const res = await deleteSessions(ids)
    const removed = res.data?.turns ?? turns
    // 先播收起动画再清勾选：勾选底色留到动画结束，否则行会在收缩时突然变白
    await dropSessions(ids)
    picked.value = new Set()
    ElMessage.success(`已删除 ${removed} 轮问答`)
    await settleAfterDelete()
  } catch (error) {
    // 失败时保留勾选，方便重试
  } finally {
    batchDeleting.value = false
  }
}

/**
 * 先让要删的行把高度收到 0，再从数据里摘掉。
 * <p>
 * 没有用 TransitionGroup 的 leave：它靠 position: absolute 让元素脱离文档流，
 * 高度是瞬间消失的，下面的行会"跳"到新位置再补一个位移过渡，看着像闪了一下。
 * 这里直接过渡 height，高度逐帧收，下面的行跟着逐帧上移，才是真的补位。
 */
function collapseRow(el) {
  return new Promise((resolve) => {
    let timer = 0
    let settled = false
    const finish = () => {
      if (settled) return
      settled = true
      window.clearTimeout(timer)
      el.removeEventListener('transitionend', onEnd)
      resolve()
    }
    const onEnd = (e) => {
      if (e.target === el && e.propertyName === 'height') finish()
    }

    el.style.height = `${el.getBoundingClientRect().height}px`
    el.style.overflow = 'hidden'
    // 强制读一次布局。不读的话浏览器会把"设成原高"和"设成 0"合并成一次样式计算，
    // 中间没有起始值，height 过渡不会触发，行会直接消失
    void el.offsetHeight
    el.classList.add('is-collapsing')
    el.style.height = '0px'

    el.addEventListener('transitionend', onEnd)
    // 降级动效（prefers-reduced-motion）或元素被隐藏时 transitionend 不触发，兜底收尾
    timer = window.setTimeout(finish, COLLAPSE_MS + 200)
  })
}

/** 折叠动画 → 从列表摘掉 */
async function dropSessions(sessionIds) {
  const ids = new Set(sessionIds)
  const rows = listWrap.value
    ? Array.from(listWrap.value.querySelectorAll('.record')).filter((el) =>
        ids.has(el.dataset.sessionId)
      )
    : []
  if (rows.length) {
    await Promise.all(rows.map(collapseRow))
  }

  historyList.value = historyList.value.filter((row) => !ids.has(row.sessionId))
  // 侧栏「近期对话」缓存的是同一批记录，不同步的话点进去是个已删的空会话
  chatStore.history = chatStore.history.filter((row) => !ids.has(row.sessionId))
  if (expandedKey.value && !historyList.value.some((row, i) => rowKey(row, i) === expandedKey.value)) {
    expandedKey.value = ''
  }
}

/**
 * 删完之后收拾页面的三件事：
 * 1. 本页还有记录 → 把后面的记录提上来补满，否则翻页会出现重复；
 * 2. 本页空了 → 按原页码重取（后面的页会被顶上来），还是空的再退一页；
 * 3. 彻底空了 → 退出批量模式，让空状态干净地显示出来。
 */
async function settleAfterDelete() {
  if (historyList.value.length) {
    await topUp()
    return
  }

  await fetchHistory()
  if (!historyList.value.length && currentPage.value > 1) {
    currentPage.value -= 1
    await fetchHistory()
  }
  if (!historyList.value.length) {
    batchMode.value = false
    picked.value = new Set()
  }
}

/** 从当前页补齐被删掉的空位：只追加尾部新行，已在列表里的不动，避免整页重排 */
async function topUp() {
  if (historyList.value.length >= pageSize) return
  try {
    const res = await getChatHistory(currentPage.value, pageSize, keyword.value)
    const rows = res.data || []
    const known = new Set(historyList.value.map((row) => row.id))
    const added = rows.filter((row) => !known.has(row.id))
    if (!added.length) return
    historyList.value = [...historyList.value, ...added]
    total.value =
      rows.length >= pageSize ? currentPage.value * pageSize + 1 : currentPage.value
    // 新行淡入一下，不至于凭空出现
    freshIds.value = new Set(added.map((row) => row.id))
    window.setTimeout(() => {
      freshIds.value = new Set()
    }, 420)
  } catch (error) {
    // 补齐失败不影响已经完成的删除，下次刷新就正常了
  }
}

/* ---------------- 展示 ---------------- */

function openInChat(item) {
  router.push({ path: '/chat', query: { s: item.sessionId } })
}

function splitSources(sources) {
  if (!sources) return []
  return String(sources)
    .split(/[,，;；|]/)
    .map((s) => s.trim())
    .filter(Boolean)
}

function formatTime(time) {
  if (!time) return ''
  return new Date(time).toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>

<style scoped>
.records {
  border-top: 1px solid var(--line);
}

.record {
  border-bottom: 1px solid var(--line);
  transition: background 0.18s ease;
}

.record:hover {
  background: rgba(255, 255, 255, 0.7);
}

.record.is-open {
  background: var(--surface);
  border-bottom-color: var(--line-strong);
}

.record.is-picked,
.record.is-picked:hover {
  background: var(--brand-tint);
}

/* 删除中的行：高度收到 0，下面的行跟着往上补位 */
.record.is-collapsing {
  opacity: 0;
  transform: translateY(-4px);
  border-bottom-color: transparent;
  pointer-events: none;
  transition:
    height 0.32s cubic-bezier(0.4, 0, 0.2, 1),
    opacity 0.24s ease,
    transform 0.32s cubic-bezier(0.4, 0, 0.2, 1),
    border-color 0.32s ease;
}

/* 删完后从后面补上来的行 */
.record.is-fresh {
  animation: row-in 0.32s cubic-bezier(0.22, 1, 0.36, 1) both;
}

@keyframes row-in {
  from {
    opacity: 0;
    transform: translateY(6px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

.record-head {
  width: 100%;
  display: flex;
  align-items: flex-start;
  gap: 18px;
  padding: 18px 6px;
  background: transparent;
  border: none;
  text-align: left;
  font-family: inherit;
  cursor: pointer;
}

.record-head.is-batch {
  gap: 12px;
}

.record-head:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: -2px;
}

/* 勾选框：自己画，不用 el-checkbox —— button 里套 input 是非法嵌套 */
.pick {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  margin-top: 3px;
  border: 1.5px solid var(--line-strong);
  border-radius: 6px;
  background: var(--surface);
  color: #fff;
  transition:
    background 0.16s ease,
    border-color 0.16s ease,
    transform 0.16s ease;
}

.record:hover .pick {
  border-color: var(--brand);
}

.pick.is-on {
  background: var(--brand);
  border-color: var(--brand);
}

.pick.is-off {
  opacity: 0.35;
  cursor: not-allowed;
}

.record-main {
  flex: 1;
  min-width: 0;
}

.record-top {
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.record-idx {
  color: #b6beb8;
  font-size: 11px;
  letter-spacing: 0.08em;
}

.record-top h3 {
  font-size: 15.5px;
  font-weight: 600;
  color: var(--ink);
  line-height: 1.5;
}

.record-answer {
  margin: 7px 0 0 32px;
  font-size: 13.5px;
  line-height: 1.8;
  color: var(--ink-2);
  white-space: pre-wrap;
  word-break: break-word;
}

.record-answer.is-clamped {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.record-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 10px 0 0 32px;
}

.record-time {
  font-size: 11px;
  color: #a3aca6;
  letter-spacing: 0.04em;
}

.head-tools {
  display: flex;
  align-items: center;
  gap: 12px;
}

.head-tools .search {
  width: 240px;
}

/* 「批量管理 / 完成」开关 */
.mode-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 12px;
  border: 1px solid var(--line);
  border-radius: 99px;
  background: var(--paper-2);
  font-family: inherit;
  font-size: 12.5px;
  color: var(--ink-2);
  white-space: nowrap;
  cursor: pointer;
  transition:
    background 0.16s ease,
    border-color 0.16s ease,
    color 0.16s ease;
}

.mode-btn:hover {
  border-color: var(--line-strong);
  color: var(--ink);
}

.mode-btn.is-on {
  background: var(--brand-soft);
  border-color: #cfe0d9;
  color: var(--brand-deep);
}

/* 批量工具条：跟着滚动贴在顶部，滚到列表深处也能直接删 */
.batch-bar {
  position: sticky;
  top: 0;
  z-index: 6;
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 12px;
  padding: 9px 14px;
  border: 1px solid var(--line);
  border-radius: var(--r-md);
  background: rgba(251, 249, 244, 0.94);
  backdrop-filter: blur(8px);
  /* 平铺纸面，靠发丝线分层 */
}

.batch-all {
  --el-checkbox-font-size: 12.5px;
  height: 24px;
}

.batch-count {
  font-size: 12.5px;
  color: var(--ink-3);
}

.batch-count strong {
  font-family: var(--font-mono);
  font-size: 14px;
  font-weight: 600;
  color: var(--brand-deep);
}

.batch-ops {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-left: auto;
}

.text-btn {
  padding: 0;
  border: none;
  background: transparent;
  font-family: inherit;
  font-size: 12.5px;
  color: var(--ink-3);
  cursor: pointer;
  transition: color 0.16s ease;
}

.text-btn:hover:not(:disabled) {
  color: var(--ink);
}

.text-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.bar-enter-active,
.bar-leave-active {
  transition:
    opacity 0.18s ease,
    transform 0.18s ease;
}

.bar-enter-from,
.bar-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}

.record-actions {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
}

.record-open {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 0;
  border: none;
  background: transparent;
  font-family: inherit;
  font-size: 11.5px;
  color: #9aa39d;
  cursor: pointer;
  transition: color 0.16s ease;
}

.record-open:hover {
  color: var(--brand);
}

.record-open.is-danger:hover {
  color: #b4432f;
}

.session-name {
  color: var(--brand);
  border-color: rgba(47, 111, 79, 0.28);
}

.link-btn {
  margin-left: 6px;
  padding: 0;
  border: none;
  background: transparent;
  font-family: inherit;
  font-size: inherit;
  color: var(--brand);
  cursor: pointer;
  text-decoration: underline;
}

.record-caret {
  margin-top: 6px;
  color: #b6beb8;
  transition:
    transform 0.2s ease,
    color 0.2s ease;
}

.record.is-open .record-caret {
  transform: rotate(180deg);
  color: var(--brand);
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 22px;
}

@media (max-width: 900px) {
  .record-answer,
  .record-meta {
    margin-left: 0;
  }
  .record-head {
    padding: 15px 2px;
  }
}

/* 窄屏：搜索框独占一行；"N 条记录" 与批量开关并排，不各占一整行 */
@media (max-width: 760px) {
  .page-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }
  .head-tools {
    width: 100%;
    flex-wrap: wrap;
    gap: 8px 10px;
  }
  .head-tools .search {
    width: 100%;
    flex: 1 0 100%;
  }
  .batch-bar {
    flex-wrap: wrap;
    gap: 8px 12px;
  }
  .batch-ops {
    width: 100%;
    margin-left: 0;
    justify-content: space-between;
  }
  .record-meta {
    margin-left: 0;
  }
  .record-answer {
    margin-left: 0;
  }
  .record-actions {
    width: 100%;
    margin-left: 0;
    justify-content: flex-start;
  }
}
</style>
