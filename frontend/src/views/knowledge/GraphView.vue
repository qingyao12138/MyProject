<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">知识图谱</h2>
      </div>
      <div class="panel-actions">
        <el-button v-if="canRebuild" size="small" :loading="rebuilding" @click="rebuild">重建图谱</el-button>
        <el-button text class="refresh" @click="loadStats">刷新</el-button>
      </div>
    </header>

    <section class="stat-row">
      <div class="stat-card">
        <span class="stat-k">实体总数</span>
        <span class="stat-v">{{ stats.totalEntities ?? '—' }}</span>
      </div>
      <div class="stat-card">
        <span class="stat-k">关系总数</span>
        <span class="stat-v">{{ stats.totalRelations ?? '—' }}</span>
      </div>
      <div class="stat-card">
        <span class="stat-k">数据源</span>
        <span class="stat-v small">结构化</span>
      </div>
    </section>

    <div class="grid-2">
      <section class="panel">
        <div class="panel-head"><span class="panel-title">实体分布</span><small>按类型</small></div>
        <div v-if="stats.entities && stats.entities.length" class="kv-list">
          <div v-for="row in stats.entities" :key="row.type" class="kv-row">
            <span>{{ typeLabel(row.type) }}</span>
            <span class="mono">{{ row.total }}</span>
          </div>
        </div>
        <div v-else class="blank">图谱为空，点右上角「重建图谱」从现有数据生成。</div>
      </section>

      <section class="panel">
        <div class="panel-head"><span class="panel-title">关系分布</span><small>按类型</small></div>
        <div v-if="stats.relations && stats.relations.length" class="kv-list">
          <div v-for="row in stats.relations" :key="row.relation" class="kv-row">
            <span>{{ relationLabel(row.relation) }}</span>
            <span class="mono">{{ row.total }}</span>
          </div>
        </div>
        <div v-else class="blank">还没有关系。重建后会自动从导航归属、课表生成。</div>
      </section>
    </div>

    <section v-if="unmatched.length" class="panel">
      <div class="panel-head">
        <span class="panel-title">未挂接正式部门</span>
        <small>导航里的叫法与部门表对不上，已建独立节点，建议补别名</small>
      </div>
      <div class="tags">
        <el-tag v-for="name in unmatched" :key="name" type="warning" size="small">{{ name }}</el-tag>
      </div>
    </section>

    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">多跳查询试验</span>
        <small>输入问题，看图谱能否补出跨实体事实</small>
      </div>
      <div class="query-bar">
        <el-input v-model="question" placeholder="例如：教务处负责办理哪些事项" clearable @keyup.enter="runQuery" />
        <el-button type="primary" :loading="querying" @click="runQuery">查询</el-button>
      </div>

      <div v-if="result" class="result">
        <p class="result-line">
          <strong>命中实体：</strong>
          <span v-if="!result.matched || !result.matched.length">无</span>
          <el-tag v-for="m in result.matched" :key="m.type + m.name" size="small" class="tag">{{ m.name }}</el-tag>
        </p>
        <pre v-if="result.context" class="context">{{ result.context }}</pre>
        <p v-else class="blank">没有可用的图谱事实。换个包含具体部门/课程名的问题试试。</p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getGraphStats, queryGraph, rebuildGraph } from '../../api/graph'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
const canRebuild = computed(() => userStore.isAdmin() || userStore.has('knowledge:reindex'))

const stats = ref({})
const unmatched = computed(() => stats.value.unmatchedDepartments || [])
const rebuilding = ref(false)
const question = ref('教务处负责办理哪些事项')
const querying = ref(false)
const result = ref(null)

const TYPE_LABELS = {
  DEPARTMENT: '部门', NAVIGATION: '办事事项', DOCUMENT: '资料',
  COURSE: '课程', TEACHER: '教师', ROOM: '教室'
}
const RELATION_LABELS = {
  OFFERED_BY: '承办', TAUGHT_BY: '授课教师', HELD_IN: '上课地点', BELONGS_TO: '归属'
}

onMounted(loadStats)

async function loadStats() {
  try {
    const res = await getGraphStats()
    stats.value = res.data || {}
  } catch (error) {
    ElMessage.error(error?.message || '加载图谱统计失败')
  }
}

async function rebuild() {
  rebuilding.value = true
  try {
    const res = await rebuildGraph()
    const d = res.data || {}
    ElMessage.success(`重建完成：实体 ${d.entities ?? 0}，关系 ${d.relations ?? 0}`)
    await loadStats()
  } catch (error) {
    ElMessage.error(error?.message || '重建失败')
  } finally {
    rebuilding.value = false
  }
}

async function runQuery() {
  if (!question.value.trim()) return
  querying.value = true
  try {
    const res = await queryGraph(question.value.trim())
    result.value = res.data || {}
  } catch (error) {
    ElMessage.error(error?.message || '查询失败')
  } finally {
    querying.value = false
  }
}

function typeLabel(type) {
  return TYPE_LABELS[type] || type
}

function relationLabel(relation) {
  return RELATION_LABELS[relation] || relation
}
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 20px;
}

.panel-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.refresh {
  color: var(--ink-3);
  font-size: 12.5px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  margin-bottom: 18px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px 18px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid #eae5d9;
}

.stat-k {
  font-size: 12px;
  color: var(--ink-3);
}

.stat-v {
  font-family: var(--font-mono);
  font-size: 28px;
  font-weight: 500;
  color: #234a3e;
  line-height: 1.1;
}

.stat-v.small {
  font-size: 20px;
  font-family: inherit;
}

.stat-note {
  font-size: 11px;
  color: #a9b0aa;
}

.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 18px;
}

.kv-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 4px 2px 6px;
}

.kv-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: #2f3b35;
}

.query-bar {
  display: flex;
  gap: 10px;
  margin: 6px 0 14px;
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.result-line {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #2f3b35;
  margin: 0 0 10px;
}

.tag {
  margin-right: 4px;
}

.context {
  margin: 0;
  padding: 12px 14px;
  background: #f7f5ef;
  border-radius: 10px;
  font-size: 12.5px;
  line-height: 1.7;
  color: #3c4741;
  white-space: pre-wrap;
  word-break: break-word;
}

@media (max-width: 1080px) {
  .stat-row {
    grid-template-columns: 1fr;
  }

  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
