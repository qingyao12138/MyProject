<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">评价看板</h2>
      </div>

      <div class="panel-actions">
        <el-button text class="refresh" @click="fetchAll">刷新</el-button>
      </div>
    </header>

    <!-- 总体指标 -->
    <section class="stat-row">
      <div class="stat-card">
        <span class="stat-k">总评价</span>
        <span class="stat-v">{{ stats.total ?? '—' }}</span>
      </div>
      <div class="stat-card is-good">
        <span class="stat-k">有帮助</span>
        <span class="stat-v">{{ stats.good ?? '—' }}</span>
      </div>
      <div class="stat-card is-bad">
        <span class="stat-k">没帮助</span>
        <span class="stat-v">{{ stats.bad ?? '—' }}</span>
      </div>
      <div class="stat-card is-rate">
        <span class="stat-k">满意度</span>
        <span class="stat-v">{{ stats.satisfaction == null ? '—' : stats.satisfaction + '%' }}</span>
      </div>
    </section>

    <div class="grid-2">
      <!-- 分档位：答辩时最能说明"思考有没有用"的一张表 -->
      <section class="panel">
        <div class="panel-head">
          <span class="panel-title">分思考档位</span>
          <small>看满意度，不只看耗时</small>
        </div>

        <div v-if="stats.byThinkLevel && stats.byThinkLevel.length" class="level-list">
          <div v-for="row in stats.byThinkLevel" :key="row.level" class="level-row">
            <div class="level-head">
              <span class="level-name">{{ levelLabel(row.level) }}</span>
              <span class="level-num mono">{{ row.good }} / {{ row.total }}</span>
              <span class="level-rate">{{ row.satisfaction == null ? '—' : row.satisfaction + '%' }}</span>
            </div>
            <div class="bar">
              <span class="bar-fill" :style="{ width: (row.satisfaction || 0) + '%' }"></span>
            </div>
          </div>
        </div>
        <div v-else class="blank">还没有评价数据。在聊天页给几条回答点赞或踩之后就会出现。</div>
      </section>

      <!-- 差评原因：直接指向下一步该做什么 -->
      <section class="panel">
        <div class="panel-head">
          <span class="panel-title">差评原因</span>
          <small>指向"补文档"还是"调提示词"</small>
        </div>

        <div v-if="stats.byReason && stats.byReason.length" class="reason-list">
          <div v-for="row in stats.byReason" :key="row.reason" class="reason-row">
            <span class="reason-name">{{ row.reason }}</span>
            <div class="bar">
              <span class="bar-fill is-warn" :style="{ width: reasonWidth(row.total) }"></span>
            </div>
            <span class="reason-num mono">{{ row.total }}</span>
          </div>
        </div>
        <div v-else class="blank">暂无差评。</div>
      </section>
    </div>

    <!-- 缺口清单：差评最多的问题，就是最该补的资料 -->
    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          知识库缺口清单
          <small>{{ gaps.length }} 类问题</small>
        </span>
      </div>

      <el-table v-if="gaps.length" :data="gaps" v-loading="loading">
        <el-table-column type="index" width="52" label="#" />
        <el-table-column prop="question" label="被踩的问题" min-width="260" show-overflow-tooltip />
        <el-table-column label="次数" width="80">
          <template #default="{ row }">
            <span class="badge">{{ row.total }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="reasons" label="主要原因" width="150" show-overflow-tooltip />
        <el-table-column prop="comments" label="用户补充" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.comments || '—' }}</template>
        </el-table-column>
        <el-table-column label="最近一次" width="150">
          <template #default="{ row }">
            <span class="mono time">{{ formatTime(row.lastTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="处理状态" width="112" fixed="right">
          <template #default="{ row }">
            <el-tag v-if="row.pendingStatus === 1" type="success" size="small">已补录</el-tag>
            <el-tag v-else-if="row.pendingStatus === 0" type="warning" size="small">待答疑</el-tag>
            <el-button v-else link type="primary" size="small" @click="promote(row)">转待办</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-else-if="!loading" class="blank">还没有差评，缺口清单为空。</div>
    </section>

    <!-- 最近差评明细：单条排查用 -->
    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">最近差评</span>
        <small>按时间倒序，最多 50 条</small>
      </div>

      <el-table v-if="recent.length" :data="recent" v-loading="loading">
        <el-table-column prop="username" label="用户" width="110">
          <template #default="{ row }">{{ row.username || '—' }}</template>
        </el-table-column>
        <el-table-column prop="question" label="问题" min-width="220" show-overflow-tooltip />
        <el-table-column prop="reason" label="原因" width="110" />
        <el-table-column prop="comment" label="补充" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.comment || '—' }}</template>
        </el-table-column>
        <el-table-column label="档位" width="90">
          <template #default="{ row }">{{ levelLabel(row.think_level) }}</template>
        </el-table-column>
        <el-table-column label="时间" width="150">
          <template #default="{ row }">
            <span class="mono time">{{ formatTime(row.create_time) }}</span>
          </template>
        </el-table-column>
      </el-table>
      <div v-else-if="!loading" class="blank">暂无差评明细。</div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getAnswerFeedbackGaps, getAnswerFeedbackRecent, getAnswerFeedbackStats, promoteGap } from '../../api/feedback'

const loading = ref(false)
const stats = ref({})
const gaps = ref([])
const recent = ref([])

const LEVELS = { off: '关闭', low: '轻度', medium: '中度', high: '深度', unknown: '未知' }

onMounted(fetchAll)

async function fetchAll() {
  loading.value = true
  try {
    // 三个请求互不依赖，并行发；看板本来就该一次刷新到位
    const [statsRes, gapsRes, recentRes] = await Promise.all([
      getAnswerFeedbackStats(),
      getAnswerFeedbackGaps(),
      getAnswerFeedbackRecent(-1, 50)
    ])
    stats.value = statsRes.data || {}
    gaps.value = gapsRes.data || []
    recent.value = recentRes.data || []
  } catch (error) {
    console.error('加载评价看板失败', error)
  } finally {
    loading.value = false
  }
}

const maxReason = computed(() => Math.max(1, ...(stats.value.byReason || []).map((r) => r.total)))

/**
 * 把一条缺口转成待解答问题，进入部门答疑流转。
 * 部门管理员回答后，答案会自动切块入库，这类问题下次就能命中——
 * 这是「踩 → 缺口 → 补录 → 重新可答」闭环的入口。
 */
async function promote(row) {
  try {
    await ElMessageBox.confirm(
      `把「${row.question}」转成待解答问题，进入部门答疑公共池。管理员回答后会自动补录进知识库。`,
      '转待办',
      { confirmButtonText: '转待办', cancelButtonText: '取消', type: 'info' }
    )
  } catch {
    return
  }
  try {
    const res = await promoteGap(row.question)
    if (res?.data) {
      ElMessage.success('已转入待解答公共池')
    } else {
      ElMessage.info('同类问题已在流转中，未重复创建')
    }
    await fetchAll()
  } catch (error) {
    ElMessage.error(error?.message || '转待办失败，请稍后重试')
  }
}

function reasonWidth(count) {
  return Math.round((count / maxReason.value) * 100) + '%'
}

function levelLabel(level) {
  return LEVELS[level] || level || '—'
}

function formatTime(time) {
  if (!time) return '—'
  return new Date(time).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>

<style scoped>
.page-head {
  margin-bottom: 20px;
}

.refresh {
  color: var(--ink-3);
  font-size: 12.5px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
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
  letter-spacing: 0.3px;
}

.stat-v {
  font-family: var(--font-mono);
  font-size: 28px;
  font-weight: 500;
  color: #234a3e;
  line-height: 1.1;
}

.stat-card.is-good .stat-v {
  color: var(--brand);
}

.stat-card.is-bad .stat-v {
  color: #b8563f;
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

.level-list,
.reason-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 4px 2px 6px;
}

.level-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 6px;
}

.level-name {
  font-size: 13px;
  color: #2f3b35;
  font-weight: 500;
}

.level-num {
  font-size: 11px;
  color: var(--ink-3);
}

.level-rate {
  margin-left: auto;
  font-family: var(--font-mono);
  font-size: 12.5px;
  color: var(--brand);
  font-weight: 500;
}

.bar {
  height: 6px;
  border-radius: 999px;
  background: #f0ece1;
  overflow: hidden;
}

.bar-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: var(--brand);
  transition: width 0.4s var(--ease);
}

.bar-fill.is-warn {
  background: var(--accent);
}

.reason-row {
  display: grid;
  grid-template-columns: 96px 1fr 40px;
  align-items: center;
  gap: 10px;
}

.reason-name {
  font-size: 12.5px;
  color: #3c4741;
}

.reason-num {
  text-align: right;
  font-size: 12px;
  color: var(--ink-3);
}

.panel-hint {
  font-size: 11.5px;
  color: #a9b0aa;
}

.badge {
  display: inline-block;
  min-width: 22px;
  text-align: center;
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(184, 86, 63, 0.1);
  color: #b8563f;
  font-family: var(--font-mono);
  font-size: 11.5px;
}

.time {
  color: var(--ink-3);
  font-size: 11.5px;
}

@media (max-width: 1080px) {
  .stat-row {
    grid-template-columns: repeat(2, 1fr);
  }

  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
