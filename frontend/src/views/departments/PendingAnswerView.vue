<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getPendingQuestions, answerPendingQuestion, closePendingQuestion } from '../../api/pending'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const statusFilter = ref(0) // 默认看待解答
const drafts = ref({})      // id -> 回答草稿
const submitting = ref(null)

async function fetchList() {
  loading.value = true
  try {
    const params = { page: page.value, size: size.value }
    if (statusFilter.value !== null) params.status = statusFilter.value
    const res = await getPendingQuestions(params)
    list.value = res.data.records || []
    total.value = res.data.total || 0
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

function switchStatus(v) {
  statusFilter.value = v
  page.value = 1
  fetchList()
}

const statusMeta = (s) => ({
  0: { text: '待解答', type: 'warning' },
  1: { text: '已解答', type: 'success' },
  2: { text: '已关闭', type: 'info' }
}[s] || { text: '未知', type: 'info' })

async function submitAnswer(row) {
  const answer = (drafts.value[row.id] || '').trim()
  if (answer.length < 5) {
    ElMessage.warning('回答至少 5 个字')
    return
  }
  submitting.value = row.id
  try {
    const res = await answerPendingQuestion(row.id, answer)
    ElMessage.success(res.data?.message || '回答已发布并加入知识库')
    drafts.value[row.id] = ''
    await fetchList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = null
  }
}

async function closeQuestion(row) {
  try {
    await ElMessageBox.confirm('关闭后该问题不再出现在待解答列表（不可恢复）。', '关闭问题',
      { type: 'warning' })
  } catch {
    return
  }
  try {
    await closePendingQuestion(row.id)
    ElMessage.success('已关闭')
    await fetchList()
  } catch (e) {
    // 拦截器已提示
  }
}

const deptLabel = (row) => {
  if (row.chosenDepartmentName) return `直派：${row.chosenDepartmentName}`
  return row.suggestedDepartmentName
    ? `公共池 · 疑似${row.suggestedDepartmentName}`
    : '公共池'
}

onMounted(fetchList)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>部门答疑</h2>
        <p class="tip">
          学生提问未命中知识库时可提交到这里。你的回答会立即切块向量化入库——
          之后学生再问同样的问题，系统会直接答出来。公共池的问题任何部门都可认领。
        </p>
      </div>
      <el-radio-group :model-value="statusFilter" @update:model-value="switchStatus">
        <el-radio-button :value="0">待解答</el-radio-button>
        <el-radio-button :value="1">已解答</el-radio-button>
        <el-radio-button :value="2">已关闭</el-radio-button>
        <el-radio-button :value="null">全部</el-radio-button>
      </el-radio-group>
    </div>

    <div v-loading="loading" class="cards">
      <div v-for="row in list" :key="row.id" class="card" :class="{ done: row.status !== 0 }">
        <div class="card-head">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
          <span class="dept-tag" :class="{ pool: !row.chosenDepartmentName }">
            {{ deptLabel(row) }}
          </span>
          <span class="meta">{{ row.studentName || ('用户#' + row.userId) }} ·
            {{ (row.createTime || '').replace('T', ' ').slice(0, 16) }}</span>
        </div>

        <p class="question">{{ row.question }}</p>

        <template v-if="row.status === 0">
          <el-input
            v-model="drafts[row.id]"
            type="textarea"
            :rows="3"
            maxlength="5000"
            show-word-limit
            placeholder="给出明确、可执行的答复（材料、地点、时限、联系方式）。这段文字会直接进入知识库。" />
          <div class="actions">
            <el-button type="primary" :loading="submitting === row.id"
                       @click="submitAnswer(row)">提交回答并入知识库</el-button>
            <el-button plain @click="closeQuestion(row)">关闭（无效/重复）</el-button>
          </div>
        </template>

        <template v-else>
          <div class="answer">
            <span class="answer-label">答复：</span>{{ row.answer }}
          </div>
          <div class="meta answer-meta">
            {{ row.answeredByName || '—' }} 回答于
            {{ (row.answeredAt || '').replace('T', ' ').slice(0, 16) }}
            <template v-if="row.documentId">
              · <span class="ok">已入知识库（文档 #{{ row.documentId }}）</span>
            </template>
          </div>
        </template>
      </div>

      <el-empty v-if="!loading && list.length === 0"
                :description="statusFilter === 0 ? '暂无待解答问题' : '没有记录'" />
    </div>

    <el-pagination
      v-if="total > size"
      class="pager"
      background
      layout="prev, pager, next, total"
      :total="total"
      :page-size="size"
      :current-page="page"
      @current-change="(p) => { page = p; fetchList() }" />
  </div>
</template>

<style scoped>
.page { padding: 20px 24px; max-width: 1080px; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; margin-bottom: 14px; }
.page-head h2 { margin: 0 0 6px; font-size: 18px; }
.tip { margin: 0; font-size: 12.5px; color: var(--el-text-color-secondary); line-height: 1.6; max-width: 640px; }
.cards { display: flex; flex-direction: column; gap: 12px; }
.card { border: 1px solid var(--el-border-color); border-radius: 12px; padding: 14px 16px; background: var(--el-bg-color); }
.card.done { opacity: .85; }
.card-head { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 8px; }
.dept-tag { font-size: 12px; padding: 2px 8px; border-radius: 999px; background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.dept-tag.pool { background: var(--el-color-warning-light-9); color: var(--el-color-warning); }
.meta { font-size: 12px; color: var(--el-text-color-secondary); }
.question { margin: 0 0 10px; font-size: 15px; line-height: 1.7; font-weight: 500; }
.actions { display: flex; gap: 10px; margin-top: 10px; }
.answer { background: var(--el-fill-color-light); border-radius: 8px; padding: 10px 12px; font-size: 13.5px; line-height: 1.75; white-space: pre-wrap; }
.answer-label { color: var(--el-text-color-secondary); }
.answer-meta { margin-top: 8px; }
.ok { color: var(--el-color-success); }
.pager { margin-top: 16px; display: flex; justify-content: center; }
</style>
