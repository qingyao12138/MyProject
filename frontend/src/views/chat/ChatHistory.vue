<template>
  <div class="page">
    <header class="page-head">
      <div>
        <p class="eyebrow">Chat history</p>
        <h2 class="head-title">问答历史</h2>
        <p class="head-sub">按时间倒序保存的提问记录，点开任意一条可看完整回答与引用文档。</p>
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
      </div>
    </header>

    <div v-if="historyList.length" class="records">
      <article
        v-for="(item, i) in historyList"
        :key="item.id || i"
        class="record"
        :class="{ 'is-open': expanded === i }"
      >
        <button type="button" class="record-head" @click="toggle(i)">
          <div class="record-main">
            <div class="record-top">
              <span class="mono record-idx">
                {{ String((currentPage - 1) * pageSize + i + 1).padStart(2, '0') }}
              </span>
              <h3>{{ item.question }}</h3>
            </div>

            <p class="record-answer" :class="{ 'is-clamped': expanded !== i }">
              {{ item.answer }}
            </p>

            <div class="record-meta">
              <span class="mono record-time">{{ formatTime(item.createTime) }}</span>
              <span v-if="item.sessionTitle" class="chip session-name">
                会话：{{ item.sessionTitle }}
              </span>
              <span v-for="s in splitSources(item.sources)" :key="s" class="chip">{{ s }}</span>
              <span v-if="item.sessionId" class="record-actions">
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

          <el-icon class="record-caret" :size="14"><ArrowDown /></el-icon>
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
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowDown, ArrowRight, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteSession, getChatHistory, renameSession } from '../../api/chat'

const router = useRouter()

const loading = ref(false)
const historyList = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = 20
const expanded = ref(-1)
const keyword = ref('')

onMounted(() => {
  fetchHistory()
})

async function fetchHistory() {
  loading.value = true
  expanded.value = -1
  try {
    const res = await getChatHistory(currentPage.value, pageSize, keyword.value)
    historyList.value = res.data
    total.value =
      res.data.length >= pageSize
        ? currentPage.value * pageSize + 1
        : currentPage.value * pageSize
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

/** 删除：连轮次与评价一起删，必须明确告诉用户删多少 */
async function deleteItem(item) {
  const turns = historyList.value.filter((row) => row.sessionId === item.sessionId).length
  try {
    await ElMessageBox.confirm(
      `将删除该会话的 ${turns} 轮问答及其评价记录，删除后不可恢复。`,
      '删除会话',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
    await deleteSession(item.sessionId)
    historyList.value = historyList.value.filter((row) => row.sessionId !== item.sessionId)
    ElMessage.success('会话已删除')
    // 删完了当前页可能空了，回到上一页
    if (!historyList.value.length && currentPage.value > 1) {
      currentPage.value -= 1
      fetchHistory()
    }
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error('删除失败，请重试')
    }
  }
}

function toggle(i) {
  expanded.value = expanded.value === i ? -1 : i
}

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

.record-head:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: -2px;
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
  transition: transform 0.2s ease, color 0.2s ease;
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

/* 窄屏：搜索框独占一行，操作按钮换行不再右推 */
@media (max-width: 760px) {
  .page-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }
  .head-tools {
    width: 100%;
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .head-tools .search {
    width: 100%;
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
