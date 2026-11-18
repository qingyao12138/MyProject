<template>
  <div class="page">
    <header class="page-head">
      <div>
        <p class="eyebrow">Audit</p>
        <h2 class="head-title">操作日志</h2>
        <p class="head-sub">
          记录登录、文档改动、审核、删除等敏感操作，用于追溯「谁、从哪、在什么时候、做了什么、成没成」。
          查询接口不记录，避免淹没真正的关键操作。
        </p>
      </div>
    </header>

    <section class="panel">
      <div class="filters">
        <el-select
          v-model="filters.module"
          placeholder="全部模块"
          clearable
          class="f-select"
          @change="reload"
        >
          <el-option label="登录认证" value="AUTH" />
          <el-option label="知识库" value="KNOWLEDGE" />
          <el-option label="用户" value="USER" />
        </el-select>

        <el-input
          v-model="filters.username"
          placeholder="用户名"
          clearable
          class="f-input"
          @keyup.enter="reload"
          @clear="reload"
        />

        <el-select
          v-model="filters.result"
          placeholder="全部结果"
          clearable
          class="f-select narrow"
          @change="reload"
        >
          <el-option label="成功" :value="1" />
          <el-option label="失败" :value="0" />
        </el-select>

        <el-date-picker
          v-model="filters.range"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          class="f-date"
          @change="reload"
        />

        <el-button type="primary" @click="reload">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        size="small"
        empty-text="暂无日志：敏感操作发生后这里会自动出现记录"
      >
        <el-table-column label="时间" width="168">
          <template #default="{ row }">
            <span class="mono">{{ formatTime(row.createTime) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作人" width="120">
          <template #default="{ row }">
            {{ row.username || (row.userId ? '#' + row.userId : '匿名') }}
          </template>
        </el-table-column>

        <el-table-column label="模块" width="96">
          <template #default="{ row }">
            <span class="module-chip">{{ moduleLabel(row.module) }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="operation" label="动作" width="132" />

        <el-table-column prop="detail" label="详情" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="detail mono">{{ row.detail || '-' }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="ip" label="IP" width="132">
          <template #default="{ row }">
            <span class="mono">{{ row.ip || '-' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="结果" width="84">
          <template #default="{ row }">
            <span :class="['status', row.result === 1 ? 'ok' : 'fail']">
              {{ row.result === 1 ? '成功' : '失败' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="耗时" width="84">
          <template #default="{ row }">
            <span class="mono">{{ row.costMs != null ? row.costMs + 'ms' : '-' }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="errorMsg" label="失败原因" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="fail-text">{{ row.errorMsg || '' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          background
          @current-change="load"
          @size-change="reload"
        />
      </div>
    </section>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { getOperationLogs } from '../../api/operationLog'

const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const loading = ref(false)

const filters = ref({
  module: '',
  username: '',
  result: null,
  range: []
})

const MODULE_LABEL = {
  AUTH: '登录认证',
  KNOWLEDGE: '知识库',
  USER: '用户',
  CHAT: '问答'
}

function moduleLabel(module) {
  return MODULE_LABEL[module] || module || '-'
}

function formatTime(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 19)
}

async function load() {
  loading.value = true
  try {
    const res = await getOperationLogs({
      page: page.value,
      size: size.value,
      module: filters.value.module || undefined,
      username: filters.value.username || undefined,
      // 0 是有效值（失败），不能用 || 兜底，否则筛「失败」会变成不筛
      result: filters.value.result ?? undefined,
      start: filters.value.range?.[0] || undefined,
      end: filters.value.range?.[1] || undefined
    })
    rows.value = res.data?.records || []
    total.value = res.data?.total || 0
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

function reset() {
  filters.value = { module: '', username: '', result: null, range: [] }
  reload()
}

onMounted(load)
</script>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 16px;
}

.f-select {
  width: 140px;
}

.f-select.narrow {
  width: 120px;
}

.f-input {
  width: 160px;
}

.f-date {
  width: 250px;
}

.module-chip {
  font-size: 12px;
  padding: 1px 8px;
  border-radius: 10px;
  background: var(--el-fill-color-light, #f5f7fa);
  color: var(--el-text-color-regular, #606266);
}

.status {
  font-size: 12px;
  font-weight: 600;
}

.status.ok {
  color: var(--el-color-success, #67c23a);
}

.status.fail {
  color: var(--el-color-danger, #f56c6c);
}

.detail {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
}

.fail-text {
  font-size: 12px;
  color: var(--el-color-danger, #f56c6c);
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

@media (max-width: 720px) {
  .f-select,
  .f-select.narrow,
  .f-input,
  .f-date {
    width: 100%;
  }
}
</style>
