<template>
  <div class="page">
    <header class="page-head">
      <div>
        <p class="eyebrow">Analytics</p>
        <h2 class="head-title">数据统计</h2>
        <p class="head-sub">问答记录、知识文档与注册用户的总体情况，用于观察哪些问题最常被问到、知识库还缺什么。</p>
      </div>
    </header>

    <!-- 六个数字：问答与知识库各三项，横向看是两组 -->
    <div class="metrics">
      <div v-for="m in metrics" :key="m.label" class="metric">
        <span class="metric-label mono">{{ m.label }}</span>
        <strong class="metric-value">{{ m.value }}</strong>
        <span class="metric-note">{{ m.note }}</span>
      </div>
    </div>

    <div class="two-col">
      <!-- 好评率 -->
      <section class="panel">
        <div class="panel-head">
          <span class="panel-title">
            答案好评率
            <small>{{ feedback.total || 0 }} 次评价</small>
          </span>
          <span class="panel-note mono">rating = 1 / -1</span>
        </div>

        <div v-if="feedback.total" class="rate">
          <div class="rate-num">{{ feedback.goodRate }}<span>%</span></div>
          <div class="rate-track">
            <span class="rate-fill" :style="{ width: feedback.goodRate + '%' }"></span>
          </div>
          <div class="rate-note">
            <span class="ok">好评 {{ feedback.good }}</span>
            <span class="fail">差评 {{ feedback.bad }}</span>
          </div>
        </div>
        <div v-else class="blank">还没有评价数据。用户在下拉菜单里点「有帮助 / 没帮助」后会出现在这里。</div>
      </section>

      <!-- 知识库来源分布 -->
      <section class="panel">
        <div class="panel-head">
          <span class="panel-title">
            知识来源
            <small>Top 10</small>
          </span>
          <span class="panel-note mono">按文档数</span>
        </div>

        <div v-if="sources.length" class="bars compact">
          <div v-for="(item, i) in sources" :key="i" class="bar-row">
            <span class="mono rank">{{ String(i + 1).padStart(2, '0') }}</span>
            <div class="bar-body">
              <div class="bar-head">
                <span class="bar-q">{{ item.source }}</span>
                <span class="mono bar-count">{{ item.count }}</span>
              </div>
              <span class="bar-track">
                <span class="bar-fill" :style="{ width: sourceWidth(item.count) }"></span>
              </span>
            </div>
          </div>
        </div>
        <div v-else class="blank">还没有文档数据。</div>
      </section>
    </div>

    <!-- 近 14 天提问趋势 -->
    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          近 14 天提问趋势
          <small>共 {{ trendTotal }} 条</small>
        </span>
        <span class="panel-note mono">无提问的日期补 0</span>
      </div>

      <div v-if="trend.length" class="trend-wrap">
        <div class="trend">
          <div v-for="p in trend" :key="p.date" class="trend-col">
            <span class="trend-value mono">{{ p.count }}</span>
            <span class="trend-bar" :style="{ height: trendHeight(p.count) }"></span>
            <span class="trend-date mono">{{ p.date }}</span>
          </div>
        </div>
      </div>
      <div v-else class="blank">还没有提问数据。</div>
    </section>

    <!-- 热门问题 -->
    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          热门问题
          <small>Top 10</small>
        </span>
        <span class="panel-note mono">按提问次数排序</span>
      </div>

      <div v-if="hotQuestions.length" class="bars">
        <div v-for="(item, i) in hotQuestions" :key="i" class="bar-row">
          <span class="mono rank">{{ String(i + 1).padStart(2, '0') }}</span>
          <div class="bar-body">
            <div class="bar-head">
              <span class="bar-q">{{ item.question }}</span>
              <span class="mono bar-count">{{ item.count }}</span>
            </div>
            <span class="bar-track">
              <span class="bar-fill" :style="{ width: barWidth(item.count) }"></span>
            </span>
          </div>
        </div>
      </div>

      <div v-else class="blank">还没有提问数据，问答产生后这里会出现排行。</div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getStatistics } from '../../api/statistics'

const statistics = ref({})

const metrics = computed(() => [
  { label: 'Total questions', value: statistics.value.totalQuestions || 0, note: '累计问答条数' },
  { label: 'Sessions', value: statistics.value.totalSessions || 0, note: '独立会话数' },
  { label: 'Users', value: statistics.value.totalUsers || 0, note: '注册用户数' },
  {
    label: 'Documents',
    value: statistics.value.totalDocuments || 0,
    note: `已发布 · 待审 ${statistics.value.pendingDocuments || 0}`
  },
  { label: 'Chunks', value: statistics.value.totalChunks || 0, note: '可检索分块数' },
  {
    label: 'Offline',
    value: statistics.value.offlineDocuments || 0,
    note: '已下架文档'
  }
])

const feedback = computed(() => statistics.value.feedback || {})
const trend = computed(() => statistics.value.trend || [])
const sources = computed(() => statistics.value.sources || [])
const hotQuestions = computed(() => statistics.value.hotQuestions || [])

const trendTotal = computed(() =>
  trend.value.reduce((sum, item) => sum + (Number(item.count) || 0), 0)
)

const maxTrend = computed(() =>
  trend.value.reduce((max, item) => Math.max(max, Number(item.count) || 0), 0)
)

const maxSource = computed(() =>
  sources.value.reduce((max, item) => Math.max(max, Number(item.count) || 0), 0)
)

const maxCount = computed(() =>
  hotQuestions.value.reduce((max, item) => Math.max(max, Number(item.count) || 0), 0)
)

function barWidth(count) {
  if (!maxCount.value) return '0%'
  return `${Math.max(6, (Number(count) / maxCount.value) * 100)}%`
}

function sourceWidth(count) {
  if (!maxSource.value) return '0%'
  return `${Math.max(6, (Number(count) / maxSource.value) * 100)}%`
}

/** 柱高按当日最大值等比缩放，最小 4% 保证「有 1 条」也看得见 */
function trendHeight(count) {
  if (!maxTrend.value) return '4%'
  return `${Math.max(4, (Number(count) / maxTrend.value) * 100)}%`
}

onMounted(fetchStatistics)

async function fetchStatistics() {
  try {
    const res = await getStatistics()
    statistics.value = res.data || {}
  } catch (error) {
    console.error('获取统计数据失败', error)
  }
}
</script>

<style scoped>
.metrics {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 1px;
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  background: var(--line);
  overflow: hidden;
  margin-bottom: 18px;
}

.metric {
  padding: 20px 22px 18px;
  background: var(--surface);
}

.metric-label {
  display: block;
  font-size: 10px;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: #a3aca6;
}

.metric-value {
  display: block;
  margin: 8px 0 2px;
  font-family: var(--font-display);
  font-size: 36px;
  font-weight: 600;
  line-height: 1.1;
  letter-spacing: -0.02em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.metric-note {
  font-size: 12px;
  color: var(--ink-3);
}

.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
  margin-bottom: 18px;
}

.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.panel-title small {
  margin-left: 6px;
  font-size: 11px;
  font-weight: 400;
  color: var(--ink-3);
}

.panel-note {
  font-size: 10.5px;
  color: #a3aca6;
  letter-spacing: 0.06em;
}

/* ---------- 好评率 ---------- */
.rate {
  padding: 20px 22px 24px;
}

.rate-num {
  font-family: var(--font-display);
  font-size: 54px;
  font-weight: 600;
  line-height: 1;
  letter-spacing: -0.03em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.rate-num span {
  font-size: 22px;
  margin-left: 2px;
  color: var(--ink-3);
}

.rate-track {
  display: block;
  height: 8px;
  margin: 14px 0 10px;
  border-radius: 99px;
  background: #f0ece2;
  overflow: hidden;
}

.rate-fill {
  display: block;
  height: 100%;
  border-radius: 99px;
  background: linear-gradient(90deg, #2f8b78, var(--brand-deep));
  transform-origin: left;
  animation: grow 0.7s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.rate-note {
  display: flex;
  gap: 18px;
  font-size: 12.5px;
}

.rate-note .ok {
  color: #2f8b78;
}

.rate-note .fail {
  color: #c25b4e;
}

/* ---------- 趋势 ---------- */
.trend-wrap {
  padding: 22px 22px 16px;
  overflow-x: auto;
}

.trend {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  min-width: 520px;
  height: 170px;
}

.trend-col {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  height: 100%;
  gap: 6px;
}

.trend-value {
  font-size: 10.5px;
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
}

.trend-bar {
  display: block;
  width: 100%;
  max-width: 26px;
  border-radius: 4px 4px 2px 2px;
  background: linear-gradient(180deg, #3aa08a, #2f8b78);
  transform-origin: bottom;
  animation: rise 0.6s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.trend-date {
  font-size: 9.5px;
  color: #a9b1ab;
  letter-spacing: 0.02em;
}

@keyframes rise {
  from {
    transform: scaleY(0);
  }
  to {
    transform: scaleY(1);
  }
}

/* ---------- 横向条形 ---------- */
.bars {
  padding: 10px 22px 22px;
}

.bars.compact {
  padding: 6px 22px 16px;
}

.bar-row {
  display: grid;
  grid-template-columns: 28px minmax(0, 1fr);
  align-items: start;
  gap: 14px;
  padding: 11px 0;
  border-bottom: 1px dashed var(--line);
}

.bar-row:last-child {
  border-bottom: none;
}

.rank {
  font-size: 11px;
  color: #b6beb8;
  letter-spacing: 0.08em;
  padding-top: 2px;
}

.bar-body {
  min-width: 0;
}

.bar-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 7px;
}

.bar-q {
  font-size: 13px;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.bar-track {
  display: block;
  height: 4px;
  border-radius: 99px;
  background: #f0ece2;
  overflow: hidden;
}

.bar-fill {
  display: block;
  height: 100%;
  border-radius: 99px;
  background: linear-gradient(90deg, #2f8b78, var(--brand-deep));
  transform-origin: left;
  animation: grow 0.7s cubic-bezier(0.22, 1, 0.36, 1) both;
}

@keyframes grow {
  from {
    transform: scaleX(0);
  }
  to {
    transform: scaleX(1);
  }
}

.bar-count {
  font-size: 12px;
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}

@media (max-width: 900px) {
  .metrics {
    grid-template-columns: 1fr 1fr;
  }
  .two-col {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .metrics {
    grid-template-columns: 1fr;
  }
  .metric-value {
    font-size: 32px;
  }
}
</style>
