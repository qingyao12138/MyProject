<template>
  <div class="page">
    <header class="page-head">
      <div>
        <h2 class="head-title">数据库接入</h2>
        <p class="head-sub">
          把业务库的表读出来、导入知识库，导入后就能在问答里被检索到。
          读库由独立的 JSON 导出器完成，本页只做启用与触发。
        </p>
      </div>
      <div class="head-actions">
        <span class="mono refresh-note">{{ lastRefresh }}</span>
        <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <!-- 开关 -->
    <section class="panel block">
      <div class="panel-head">
        <span class="panel-title">
          接入开关
          <small>仅管理员可改</small>
        </span>
        <span :class="['state', enabled ? 'on' : 'off']">
          <i class="dot"></i>{{ enabled ? '已启用' : '未启用' }}
        </span>
      </div>

      <div class="switch-row">
        <el-switch
          v-model="enabled"
          :loading="savingSwitch"
          :disabled="!canManage"
          @change="onToggle"
        />
        <p class="hint">
          {{ canManage
            ? '启用后下方「开始接入」才可用；停用只会关掉入口，不会删除已经导入的数据。'
            : '当前账号没有数据库接入权限，只能查看状态。' }}
        </p>
      </div>

      <div class="exporter">
        <span class="mono url">{{ status.exporter || '未配置导出器地址' }}</span>
        <el-tag size="small" :type="status.exporterUp ? 'success' : 'info'" effect="plain">
          {{ status.exporterUp ? '导出器在线' : '导出器未连接' }}
        </el-tag>
        <span v-if="status.outputDir" class="mono outdir" :title="status.outputDir">
          {{ status.outputDir }}
        </span>
      </div>
      <p v-if="!status.exporterUp" class="warn-line">
        导出器没连上。先在宿主机启动数据库接入服务，再回来刷新；地址在
        <code>rag.integration.exporter-base-url</code> 配置。
      </p>
    </section>

    <!-- 源库连接 -->
    <section class="panel block">
      <div class="panel-head">
        <span class="panel-title">
          源数据库
          <small>密码只在本次请求里，不落库</small>
        </span>
        <span class="mono muted">整库导出，每张表一个 JSON</span>
      </div>

      <div class="form-grid">
        <label class="field">
          <span>数据库类型</span>
          <el-select v-model="form.type" :disabled="running" @change="onType">
            <el-option label="PostgreSQL" value="postgresql" />
            <el-option label="MySQL" value="mysql" />
            <el-option label="SQL Server" value="sqlserver" />
            <el-option label="MariaDB" value="mariadb" />
            <el-option label="其他（自定义 JDBC URL）" value="custom" />
          </el-select>
        </label>

        <label v-if="form.type !== 'custom'" class="field">
          <span>Schema</span>
          <el-input v-model="form.schema" placeholder="默认，可留空" :disabled="running" />
        </label>

        <template v-if="form.type !== 'custom'">
          <label class="field">
            <span>主机</span>
            <el-input v-model="form.host" :disabled="running" />
          </label>
          <label class="field">
            <span>端口</span>
            <el-input v-model.number="form.port" :disabled="running" />
          </label>
          <label class="field">
            <span>数据库名</span>
            <el-input v-model="form.database" placeholder="student_rag" :disabled="running" />
          </label>
        </template>

        <label class="field">
          <span>用户名</span>
          <el-input v-model="form.username" :disabled="running" />
        </label>
        <label class="field">
          <span>密码</span>
          <el-input v-model="form.password" type="password" show-password :disabled="running" />
        </label>

        <label v-if="form.type === 'custom'" class="field span-2">
          <span>自定义 JDBC URL</span>
          <el-input
            v-model="form.url"
            placeholder="jdbc:oracle:thin:@127.0.0.1:1521:orcl"
            :disabled="running"
          />
        </label>
      </div>

      <div class="actions">
        <el-button
          type="primary"
          :disabled="!enabled || !canManage || running"
          :loading="submitting"
          @click="start"
        >
          开始接入
        </el-button>
        <span class="hint">
          同一张表重复接入会整体替换上一次的结果，不会堆重复数据。
        </span>
      </div>
    </section>

    <!-- 进度 -->
    <section class="panel block">
      <div class="panel-head">
        <span class="panel-title">
          本次进度
          <small>{{ status.tables?.length || 0 }} 张表</small>
        </span>
        <span class="mono muted">{{ status.message || '还没有跑过' }}</span>
      </div>

      <div class="progress-wrap">
        <el-progress
          :percentage="percent"
          :status="progressStatus"
          :stroke-width="8"
          :show-text="false"
        />
        <div class="stats">
          <div class="stat">
            <span class="v">{{ status.doneTables || 0 }}<i> / {{ status.totalTables || 0 }}</i></span>
            <span class="k">表</span>
          </div>
          <div class="stat">
            <span class="v">{{ fmtInt(status.rows) }}</span>
            <span class="k">行</span>
          </div>
          <div class="stat">
            <span class="v">{{ fmtInt(status.chunks) }}</span>
            <span class="k">分块</span>
          </div>
          <div class="stat">
            <span class="v">{{ stateLabel }}</span>
            <span class="k">状态</span>
          </div>
        </div>
      </div>

      <el-table
        :data="status.tables || []"
        size="small"
        stripe
        empty-text="开始接入后，这里会逐表显示进度"
      >
        <el-table-column prop="table" label="表名" min-width="180">
          <template #default="{ row }">
            <span class="mono">{{ row.table }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag size="small" :type="tagType(row.state)" effect="plain">
              {{ rowLabel(row.state) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="行数" width="96" align="right">
          <template #default="{ row }">
            <span class="mono">{{ fmtInt(row.rows) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="分块" width="96" align="right">
          <template #default="{ row }">
            <span class="mono">{{ fmtInt(row.chunks) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="error" label="错误" min-width="200" show-overflow-tooltip />
      </el-table>
    </section>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getIntegrationStatus, setIntegrationEnabled, startIntegration } from '../../api/integration'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
const canManage = computed(() => userStore.has('integration:manage'))

const status = reactive({
  enabled: false,
  running: false,
  exporter: '',
  exporterUp: false,
  outputDir: '',
  state: 'IDLE',
  message: '',
  totalTables: 0,
  doneTables: 0,
  rows: 0,
  chunks: 0,
  tables: []
})

const enabled = ref(false)
const loading = ref(false)
const savingSwitch = ref(false)
const submitting = ref(false)
const lastRefresh = ref('')
let timer = null

const form = reactive({
  type: 'postgresql',
  host: 'localhost',
  port: 5432,
  database: '',
  username: '',
  password: '',
  schema: '',
  url: ''
})

const DEFAULTS = { postgresql: 5432, mysql: 3306, sqlserver: 1433, mariadb: 3306, custom: '' }

const running = computed(() => status.running || status.state === 'RUNNING')
const percent = computed(() => {
  if (status.state === 'SUCCESS') return 100
  if (!status.totalTables) return 0
  return Math.min(100, Math.round((status.doneTables / status.totalTables) * 100))
})
const progressStatus = computed(() =>
  status.state === 'FAILED' ? 'exception' : status.state === 'SUCCESS' ? 'success' : ''
)
const stateLabel = computed(() => ({
  IDLE: '待命',
  RUNNING: '进行中',
  SUCCESS: '成功',
  FAILED: '失败'
}[status.state] || status.state))

function fmtInt(n) {
  return n == null ? '—' : Number(n).toLocaleString('zh-CN')
}
function tagType(state) {
  return state === 'DONE' ? 'success' : state === 'FAILED' ? 'danger' : 'info'
}
function rowLabel(state) {
  return state === 'DONE' ? '已导入' : state === 'FAILED' ? '失败' : '排队中'
}

function fill(data) {
  Object.assign(status, data || {})
  enabled.value = !!status.enabled
}

async function load() {
  loading.value = true
  try {
    const res = await getIntegrationStatus()
    fill(res.data)
    lastRefresh.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } catch (e) {
    // 拦截器已经弹过提示，这里不再重复
  } finally {
    loading.value = false
  }
}

async function onToggle(value) {
  savingSwitch.value = true
  try {
    const res = await setIntegrationEnabled(value)
    fill(res.data)
    ElMessage.success(value ? '已启用数据库接入' : '已停用数据库接入')
  } catch (e) {
    enabled.value = !value
  } finally {
    savingSwitch.value = false
  }
}

function onType(type) {
  const port = DEFAULTS[type]
  if (port !== '') form.port = port
}

function payload() {
  return {
    type: form.type,
    host: form.host,
    port: form.port || null,
    database: form.database,
    username: form.username,
    password: form.password,
    schema: form.schema,
    url: form.type === 'custom' ? form.url : ''
  }
}

async function start() {
  if (!form.username) return ElMessage.warning('请填写数据库用户名')
  if (form.type !== 'custom' && !form.database) return ElMessage.warning('请填写数据库名')

  submitting.value = true
  try {
    const res = await startIntegration(payload())
    fill(res.data)
    ElMessage.success('已开始接入，进度会自动刷新')
    ensurePolling()
  } catch (e) {
    // 拦截器提示
  } finally {
    submitting.value = false
  }
}

function ensurePolling() {
  if (timer) return
  timer = setInterval(async () => {
    await load()
    if (!status.running && status.state !== 'RUNNING') stopPolling()
  }, 2000)
}

function stopPolling() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

onMounted(async () => {
  await load()
  if (running.value) ensurePolling()
})
onBeforeUnmount(stopPolling)
</script>

<style scoped>
.block {
  margin-bottom: 18px;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.refresh-note {
  font-size: 12px;
  color: var(--ink-3);
}

.state {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
}

.state .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ink-3);
}

.state.on {
  color: #0f7a4f;
}

.state.on .dot {
  background: #0f7a4f;
}

.state.off {
  color: var(--ink-3);
}

.switch-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 22px 8px;
}

.hint {
  font-size: 13px;
  color: var(--ink-3);
  line-height: 1.6;
}

.exporter {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 8px 22px 18px;
}

.exporter .url {
  font-size: 12.5px;
}

.exporter .outdir {
  font-size: 12px;
  color: var(--ink-3);
  max-width: 46ch;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.warn-line {
  margin: 0 22px 18px;
  padding: 10px 14px;
  border-radius: 8px;
  background: rgba(216, 166, 87, 0.1);
  border: 1px solid rgba(216, 166, 87, 0.28);
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--ink-2);
}

.warn-line code {
  font-family: var(--font-mono, monospace);
  font-size: 12px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 16px;
  padding: 18px 22px 4px;
}

.form-grid .span-2 {
  grid-column: 1 / -1;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.field > span {
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-2);
}

.actions {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  padding: 16px 22px 20px;
}

.progress-wrap {
  padding: 18px 22px 6px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin: 14px 0 6px;
}

.stat {
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 10px 14px;
}

.stat .v {
  display: block;
  font-family: var(--font-mono, monospace);
  font-size: 17px;
  font-weight: 600;
}

.stat .v i {
  font-style: normal;
  font-size: 12px;
  font-weight: 400;
  color: var(--ink-3);
}

.stat .k {
  display: block;
  font-size: 11.5px;
  color: var(--ink-3);
  margin-top: 2px;
}

.panel :deep(.el-table) {
  margin-top: 8px;
}

.muted {
  color: var(--ink-3);
}

@media (max-width: 720px) {
  .form-grid,
  .stats {
    grid-template-columns: 1fr;
  }
}
</style>
