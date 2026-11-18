<template>
  <div class="page">
    <header class="page-head">
      <div>
        <p class="eyebrow">Status</p>
        <h2 class="head-title">系统状态</h2>
        <p class="head-sub">
          依赖健康、运行时长、内存与接口耗时。答辩前看一眼这里，比翻日志更快确认「系统现在能不能答」。
        </p>
      </div>
      <div class="head-actions">
        <span class="mono refresh-note">{{ lastRefresh }}</span>
        <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <!-- 依赖总览 -->
    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          依赖健康
          <small>{{ health.components?.length || 0 }} 项</small>
        </span>
        <span :class="['overall', overallClass]">{{ overallLabel }}</span>
      </div>

      <p v-if="health.hint" class="hint">{{ health.hint }}</p>

      <div class="deps">
        <div v-for="dep in health.components || []" :key="dep.name" class="dep">
          <span :class="['dot', statusClass(dep.status)]"></span>
          <div class="dep-body">
            <div class="dep-head">
              <span class="dep-name">{{ dep.name }}</span>
              <span class="mono dep-cost">{{ dep.costMs != null ? dep.costMs + 'ms' : '' }}</span>
            </div>
            <span class="dep-detail">{{ dep.detail }}</span>
          </div>
        </div>
        <div v-if="!health.components?.length" class="blank">还没有取到健康检查结果。</div>
      </div>
    </section>

    <!-- 运行指标 -->
    <div class="metrics">
      <div v-for="m in runtimeMetrics" :key="m.label" class="metric">
        <span class="metric-label mono">{{ m.label }}</span>
        <strong class="metric-value">{{ m.value }}</strong>
        <span class="metric-note">{{ m.note }}</span>
      </div>
    </div>

    <!-- 接口性能 -->
    <section class="panel">
      <div class="panel-head">
        <span class="panel-title">
          接口性能
          <small>本次启动以来</small>
        </span>
        <span class="panel-note mono">按请求量排序</span>
      </div>

      <el-table :data="httpRows" stripe size="small" empty-text="还没有接口调用记录">
        <el-table-column prop="uri" label="接口" min-width="220">
          <template #default="{ row }">
            <span class="mono uri">{{ row.uri }}</span>
          </template>
        </el-table-column>
        <el-table-column label="请求数" width="96" align="right">
          <template #default="{ row }">
            <span class="mono">{{ row.count }}</span>
          </template>
        </el-table-column>
        <el-table-column label="平均耗时" width="110" align="right">
          <template #default="{ row }">
            <span class="mono">{{ row.avgMs }}ms</span>
          </template>
        </el-table-column>
        <el-table-column label="最大耗时" width="110" align="right">
          <template #default="{ row }">
            <span class="mono">{{ row.maxMs }}ms</span>
          </template>
        </el-table-column>
        <el-table-column label="5xx" width="80" align="right">
          <template #default="{ row }">
            <span :class="['mono', row.errors > 0 ? 'err' : '']">{{ row.errors }}</span>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { getHealth, getSystemMetrics } from '../../api/system'

const metrics = ref({})
const health = ref({})
const loading = ref(false)
const lastRefresh = ref('')

const httpRows = computed(() => metrics.value.http || [])

const overallLabel = computed(() => {
  switch (health.value.status) {
    case 'UP':
      return '全部正常'
    case 'DEGRADED':
      return '部分降级'
    case 'DOWN':
      return '关键依赖不可用'
    default:
      return '未知'
  }
})

const overallClass = computed(() => statusClass(health.value.status))

const runtimeMetrics = computed(() => {
  const memory = metrics.value.memory || {}
  const cache = metrics.value.cache || {}
  const cpu = metrics.value.cpuPercent

  return [
    {
      label: 'Uptime',
      value: formatUptime(metrics.value.uptimeSeconds),
      note: '本次启动以来'
    },
    {
      label: 'Heap memory',
      value: memory.usedMb != null ? `${memory.usedMb} MB` : '—',
      note: memory.maxMb > 0 ? `上限 ${memory.maxMb} MB · ${memory.usagePercent}%` : '上限由容器决定'
    },
    {
      label: 'Process CPU',
      value: cpu >= 0 ? `${cpu}%` : '—',
      note: cpu >= 0 ? '进程占用（非整机）' : '当前平台未提供'
    },
    {
      label: 'Cache hit rate',
      value: `${cache.hitRate ?? 0}%`,
      note: `命中 ${cache.hits ?? 0} · 未命中 ${cache.misses ?? 0} · 条目 ${cache.entries ?? 0}`
    },
    {
      label: 'Threads',
      value: metrics.value.threads ?? '—',
      note: 'JVM 活跃线程数'
    }
  ]
})

function statusClass(status) {
  if (status === 'UP') return 'ok'
  if (status === 'DEGRADED') return 'warn'
  return 'down'
}

function formatUptime(seconds) {
  if (seconds == null) return '—'
  const total = Number(seconds)
  const days = Math.floor(total / 86400)
  const hours = Math.floor((total % 86400) / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  if (days > 0) return `${days}d ${hours}h`
  if (hours > 0) return `${hours}h ${minutes}m`
  return `${minutes}m`
}

async function load() {
  loading.value = true
  try {
    const [metricRes, healthRes] = await Promise.all([
      getSystemMetrics(),
      getHealth().catch(() => ({}))
    ])
    metrics.value = metricRes.data || {}
    health.value = healthRes || {}
    lastRefresh.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } finally {
    loading.value = false
  }
}

let timer = null

onMounted(() => {
  load()
  // 30 秒自动刷新：状态页通常开在答辩演示的另一台屏幕上，不该要人一直点
  timer = setInterval(load, 30000)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<style scoped>
.head-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.refresh-note {
  font-size: 11px;
  color: var(--ink-3);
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

.overall {
  font-size: 12px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 99px;
}

.overall.ok {
  color: #2f8b78;
  background: rgba(47, 139, 120, 0.1);
}

.overall.warn {
  color: #b8860b;
  background: rgba(184, 134, 11, 0.12);
}

.overall.down {
  color: #c25b4e;
  background: rgba(194, 91, 78, 0.12);
}

.hint {
  margin: 10px 22px 0;
  font-size: 12.5px;
  color: var(--ink-3);
}

.deps {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 28px;
  padding: 8px 22px 20px;
}

.dep {
  display: grid;
  grid-template-columns: 10px minmax(0, 1fr);
  gap: 10px;
  align-items: start;
  padding: 12px 0;
  border-bottom: 1px dashed var(--line);
}

.dot {
  width: 8px;
  height: 8px;
  margin-top: 5px;
  border-radius: 50%;
}

.dot.ok {
  background: #2f8b78;
}

.dot.warn {
  background: #d4a017;
}

.dot.down {
  background: #c25b4e;
}

.dep-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.dep-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.dep-cost {
  font-size: 10.5px;
  color: #a9b1ab;
}

.dep-detail {
  display: block;
  margin-top: 3px;
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--ink-3);
  word-break: break-word;
}

.metrics {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 1px;
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  background: var(--line);
  overflow: hidden;
  margin-bottom: 18px;
}

.metric {
  padding: 18px 18px 16px;
  background: var(--surface);
}

.metric-label {
  display: block;
  font-size: 9.5px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: #a3aca6;
}

.metric-value {
  display: block;
  margin: 7px 0 2px;
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.15;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.metric-note {
  font-size: 10.5px;
  line-height: 1.4;
  color: var(--ink-3);
}

.uri {
  font-size: 12px;
  color: var(--ink-2);
}

.err {
  color: #c25b4e;
  font-weight: 600;
}

@media (max-width: 1100px) {
  .metrics {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 860px) {
  .deps {
    grid-template-columns: 1fr;
  }
  .metrics {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 560px) {
  .metrics {
    grid-template-columns: 1fr;
  }
}
</style>
