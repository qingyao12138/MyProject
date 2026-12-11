<template>
  <div class="page nav-page">
    <header class="page-head">
      <div class="head-copy">
        <h2 class="head-title">办事导航</h2>
      </div>

      <div class="panel-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索事项或部门"
          clearable
          class="search"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-badge v-if="userStore.has('nav:manage')" :value="pendingCount" :hidden="!pendingCount"
                  :offset="[-4, 2]">
          <el-button plain @click="openCandidates">高频问题</el-button>
        </el-badge>
        <el-button v-if="userStore.has('nav:manage')" type="primary" @click="showAddDialog">
          添加事项
        </el-button>
      </div>
    </header>

    <div v-if="loading" v-loading="loading" class="loading-slot"></div>

    <div v-else-if="!navigationList.length" class="empty">
      <h3>还没有办事事项</h3>
      <p>在「问答」里直接提问同样能得到答案，比如「宿舍报修找谁」。</p>
      <el-button v-if="userStore.has('nav:manage')" type="primary" plain @click="showAddDialog">
        添加第一条
      </el-button>
    </div>

    <div v-else class="layout">
      <nav class="index" aria-label="办事事项">
        <p class="index-meta">共 {{ filtered.length }} 项</p>

        <ul v-if="filtered.length">
          <li v-for="item in filtered" :key="item.id">
            <button
              type="button"
              class="row"
              :class="{ 'is-active': current && current.id === item.id }"
              :aria-current="current && current.id === item.id ? 'true' : undefined"
              @click="select(item)"
            >
              <span class="row-title">{{ item.title }}</span>
              <span class="row-dept">{{ item.department || '未标注部门' }}</span>
            </button>
          </li>
        </ul>

        <p v-else class="index-none">没有匹配的事项</p>
      </nav>

      <div v-if="current" class="sheet-wrap">
        <NavDetail
          :item="current"
          :admin="userStore.has('nav:manage')"
          @remove="handleDelete"
        />
      </div>
    </div>

    <!-- 窄屏：详情用抽屉，避免右侧面板被挤成一条 -->
    <el-drawer
      v-model="drawerVisible"
      :with-header="false"
      size="92%"
      direction="rtl"
      class="nav-drawer"
    >
      <NavDetail
        v-if="current"
        :item="current"
        :admin="userStore.has('nav:manage')"
        @remove="handleDelete"
      />
    </el-drawer>

    <el-dialog v-model="addVisible" title="添加办事事项" width="560">
      <el-form :model="addForm" label-width="86px">
        <el-form-item label="事项名称" required>
          <el-input v-model="addForm.title" placeholder="例如：校园卡补办" />
        </el-form-item>
        <el-form-item label="办理部门">
          <el-input v-model="addForm.department" placeholder="例如：学生服务中心" />
        </el-form-item>
        <el-form-item label="联系方式">
          <el-input v-model="addForm.contact" placeholder="例如：学生服务中心 办事大厅" />
        </el-form-item>
        <el-form-item label="办理步骤">
          <el-input
            v-model="addForm.steps"
            type="textarea"
            :rows="4"
            placeholder="每行一个步骤"
          />
        </el-form-item>
        <el-form-item label="所需材料">
          <el-input
            v-model="addForm.materials"
            type="textarea"
            :rows="3"
            placeholder="每行一项材料"
          />
        </el-form-item>
        <el-form-item label="依据">
          <el-input v-model="addForm.source" placeholder="例如：学生手册" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" @click="handleAdd">确定</el-button>
      </template>
    </el-dialog>

    <!-- 高频问题：系统把重复提问聚成卡片，管理员审核后上架 -->
    <el-dialog v-model="candidateVisible" title="高频问题 · 导航卡片审核" width="720px" top="6vh">
      <div class="cand-toolbar">
        <p class="note" style="margin:0">
          近 90 天里被反复问到的问题，系统会自动整理成卡片，<strong>先放进这里的待审核列表</strong>。
          管理员审核通过后才会出现在左侧办事导航，学生才看得到；步骤或部门不对，
          可以先「编辑」再通过。
        </p>
        <el-button :loading="scanning" @click="scanCandidates">扫描高频问题</el-button>
      </div>

      <div v-loading="candidateLoading" class="cand-list">
        <div v-if="!candidates.length && !candidateLoading" class="cand-empty">
          还没有待审核的卡片。点「扫描高频问题」，系统会统计问答历史并生成候选。
        </div>

        <article v-for="c in candidates" :key="c.id" class="cand-card">
          <header class="cand-head">
            <strong class="cand-title">{{ c.title }}</strong>
            <span class="cand-stat">
              {{ c.sessionCount }} 个会话 · {{ c.askCount }} 次提问
            </span>
          </header>

          <p v-if="c.sampleQuestions" class="cand-samples">
            学生这样问：{{ c.sampleQuestions.split('\n').join(' / ') }}
          </p>

          <div class="cand-fields">
            <p><span class="cand-label">部门</span>{{ c.department || '未填写' }}</p>
            <p><span class="cand-label">材料</span>{{ c.materials || '未填写' }}</p>
          </div>

          <pre class="cand-steps">{{ c.steps || '（暂无步骤，可编辑补充）' }}</pre>

          <footer class="cand-actions">
            <el-button size="small" @click="editCandidate(c)">编辑</el-button>
            <el-button size="small" type="danger" plain @click="rejectCandidate(c)">驳回</el-button>
            <el-button size="small" type="primary" @click="approveCandidate(c)">通过并上架</el-button>
          </footer>
        </article>
      </div>
    </el-dialog>

    <!-- 审核前编辑：改完保存草稿，再决定通过 -->
    <el-dialog v-model="editVisible" title="编辑卡片" width="560px">
      <el-form label-width="86px">
        <el-form-item label="事项名称" required>
          <el-input v-model="editForm.title" maxlength="100" />
        </el-form-item>
        <el-form-item label="办理部门">
          <el-input v-model="editForm.department" maxlength="100" />
        </el-form-item>
        <el-form-item label="联系方式">
          <el-input v-model="editForm.contact" maxlength="100" />
        </el-form-item>
        <el-form-item label="所需材料">
          <el-input v-model="editForm.materials" type="textarea" :rows="2"
                    placeholder="每行一项材料" />
        </el-form-item>
        <el-form-item label="办理步骤">
          <el-input v-model="editForm.steps" type="textarea" :rows="6"
                    placeholder="每行一个步骤" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEdit">保存草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import NavDetail from '../../components/NavDetail.vue'
import {
  getNavigationList, addNavigation, deleteNavigation,
  scanNavCandidates, getNavCandidates, countNavCandidates,
  updateNavCandidate, approveNavCandidate, rejectNavCandidate
} from '../../api/navigation'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const loading = ref(false)
const keyword = ref('')
const navigationList = ref([])
const activeId = ref(null)
const drawerVisible = ref(false)
const addVisible = ref(false)

const addForm = reactive({
  title: '',
  department: '',
  contact: '',
  steps: '',
  materials: '',
  source: ''
})

// ---- 高频问题卡片审核 ----
const candidateVisible = ref(false)
const candidates = ref([])
const candidateLoading = ref(false)
const scanning = ref(false)
const pendingCount = ref(0)

const editVisible = ref(false)
const editForm = reactive({
  id: null, title: '', department: '', contact: '', materials: '', steps: ''
})

/**
 * 搜索在本地做：事项只有个位数到几十条，一次取全比每次敲键都打一次接口更快，
 * 也不会出现"输入时列表闪一下空白"。接口仍支持 keyword，留给数据量变大后的服务端检索。
 */
const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) return navigationList.value
  return navigationList.value.filter((it) =>
    [it.title, it.department, it.contact, it.materials, it.steps]
      .filter(Boolean)
      .some((v) => String(v).toLowerCase().includes(kw))
  )
})

const current = computed(() => {
  const list = filtered.value
  if (!list.length) return null
  return list.find((it) => it.id === activeId.value) || list[0]
})

watch(filtered, (list) => {
  if (list.length && !list.some((it) => it.id === activeId.value)) {
    activeId.value = list[0].id
  }
})

onMounted(() => {
  fetchList()
  refreshPendingCount()
})

// ---- 高频问题卡片审核 ----

async function refreshPendingCount() {
  if (!userStore.has('nav:manage')) return
  try {
    const res = await countNavCandidates()
    pendingCount.value = res.data || 0
  } catch (e) {
    // 角标只是提示，取不到不影响导航本身
  }
}

function openCandidates() {
  candidateVisible.value = true
  loadCandidates()
}

async function loadCandidates() {
  candidateLoading.value = true
  try {
    const res = await getNavCandidates(0)
    candidates.value = res.data || []
    pendingCount.value = candidates.value.length
  } catch (e) {
    console.error('获取候选卡片失败', e)
  } finally {
    candidateLoading.value = false
  }
}

async function scanCandidates() {
  scanning.value = true
  try {
    const res = await scanNavCandidates()
    ElMessage.success(res?.data?.message || '扫描完成')
    await loadCandidates()
  } catch (e) {
    // 拦截器已提示
  } finally {
    scanning.value = false
  }
}

function editCandidate(c) {
  Object.assign(editForm, {
    id: c.id,
    title: c.title || '',
    department: c.department || '',
    contact: c.contact || '',
    materials: c.materials || '',
    steps: c.steps || ''
  })
  editVisible.value = true
}

async function saveEdit() {
  if (!editForm.title.trim()) {
    ElMessage.warning('事项名称不能为空')
    return
  }
  try {
    await updateNavCandidate(editForm.id, { ...editForm })
    ElMessage.success('草稿已保存')
    editVisible.value = false
    await loadCandidates()
  } catch (e) {
    // 拦截器已提示
  }
}

async function approveCandidate(c) {
  try {
    await ElMessageBox.confirm(
      `审核通过后，「${c.title}」才会出现在左侧办事导航里，学生可见；驳回则不会上架。`,
      '审核通过并上架',
      { type: 'success', confirmButtonText: '通过上架', cancelButtonText: '再看看' }
    )
  } catch {
    return
  }
  try {
    await approveNavCandidate(c.id, {
      title: c.title,
      steps: c.steps,
      materials: c.materials,
      department: c.department,
      contact: c.contact
    })
    ElMessage.success('已上架到办事导航')
    await loadCandidates()
    await fetchList()
  } catch (e) {
    // 拦截器已提示
  }
}

async function rejectCandidate(c) {
  try {
    await ElMessageBox.confirm(
      '驳回后这张卡片不会出现在待审核列表，同一问题也不会再次生成。',
      '驳回卡片',
      { type: 'warning', confirmButtonText: '驳回', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await rejectNavCandidate(c.id)
    ElMessage.success('已驳回')
    await loadCandidates()
  } catch (e) {
    // 拦截器已提示
  }
}

async function fetchList() {
  loading.value = true
  try {
    const res = await getNavigationList()
    navigationList.value = res.data || []
    if (navigationList.value.length) activeId.value = navigationList.value[0].id
  } catch (error) {
    console.error('获取办事事项失败', error)
  } finally {
    loading.value = false
  }
}

/** 窄屏没有右侧面板，点条目直接开抽屉 */
function select(item) {
  activeId.value = item.id
  if (window.matchMedia('(max-width: 900px)').matches) drawerVisible.value = true
}

function showAddDialog() {
  Object.assign(addForm, {
    title: '',
    department: '',
    contact: '',
    steps: '',
    materials: '',
    source: ''
  })
  addVisible.value = true
}

async function handleAdd() {
  if (!addForm.title.trim()) {
    ElMessage.error('请输入事项名称')
    return
  }
  try {
    await addNavigation(addForm)
    ElMessage.success('已添加')
    addVisible.value = false
    await fetchList()
  } catch (error) {
    console.error('添加失败', error)
  }
}

async function handleDelete(item) {
  const id = typeof item === 'object' ? item.id : item
  try {
    await ElMessageBox.confirm('删除后该事项将从导航中移除。', '删除事项', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
    await deleteNavigation(id)
    ElMessage.success('已删除')
    drawerVisible.value = false
    await fetchList()
  } catch (error) {
    if (error !== 'cancel') console.error('删除失败', error)
  }
}
</script>

<style scoped>
/* ---- 高频问题卡片 ---- */
.cand-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px dashed var(--line);
}
.cand-toolbar .note { flex: 1; line-height: 1.6; }

.cand-list { max-height: 58vh; overflow-y: auto; padding-right: 4px; }
.cand-empty {
  padding: 36px 0;
  text-align: center;
  font-size: 13px;
  color: var(--ink-3);
}

.cand-card {
  padding: 14px 16px;
  margin-bottom: 10px;
  background: var(--paper-2);
  border: 1px solid var(--line);
  border-radius: 10px;
}
.cand-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}
.cand-title { font-size: 14px; color: var(--ink); }
.cand-stat { flex: none; font-size: 11.5px; color: var(--ink-3); }
.cand-samples {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ink-2);
}
.cand-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  margin-top: 8px;
  font-size: 12.5px;
  color: var(--ink-2);
}
.cand-fields p { margin: 0; }
.cand-label {
  display: inline-block;
  margin-right: 6px;
  padding: 0 6px;
  border-radius: 4px;
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-size: 11px;
}
.cand-steps {
  margin: 8px 0 0;
  padding: 10px 12px;
  max-height: 180px;
  overflow-y: auto;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 8px;
  font-family: inherit;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ink-2);
  white-space: pre-wrap;
}
.cand-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 10px;
}

.head-copy .head-sub {
  margin-top: 8px;
}

.search {
  width: 240px;
}

.loading-slot {
  height: 320px;
}

/* 左目录 + 右详情：个位数的条目量用这种版式，比卡片墙更清爽 */
.layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 26px;
  align-items: start;
}

.index {
  position: sticky;
  top: 8px;
}

.index-meta {
  font-size: 12px;
  color: var(--ink-3);
  padding: 0 14px 10px;
}

.index ul {
  list-style: none;
  border-top: 1px solid var(--line);
}

.row {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
  padding: 13px 14px;
  border: none;
  border-bottom: 1px solid var(--line);
  border-left: 2px solid transparent;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background 0.16s ease, border-color 0.16s ease;
}

.row:hover {
  background: var(--paper-2);
}

.row:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: -2px;
}

.row.is-active {
  background: var(--brand-tint);
  border-left-color: var(--brand);
}

.row-title {
  font-family: var(--font-display);
  font-size: 15.5px;
  color: var(--ink);
  letter-spacing: 0.01em;
}

.row-dept {
  font-size: 12px;
  color: var(--ink-3);
}

.index-none {
  font-size: 13px;
  color: var(--ink-3);
  padding: 18px 14px;
}

.sheet-wrap {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  /* 平铺纸面，靠发丝线分层 */
  min-height: 460px;
}

.empty {
  padding: 72px 24px;
  text-align: center;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
}

.empty h3 {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 600;
  color: var(--ink);
}

.empty p {
  margin: 10px auto 22px;
  max-width: 42ch;
  font-size: 13px;
  line-height: 1.8;
  color: var(--ink-3);
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
    gap: 0;
  }

  .sheet-wrap {
    display: none;
  }

  .search {
    width: 100%;
  }

  .panel-actions {
    width: 100%;
  }

  .row {
    padding: 15px 4px;
  }

  .index-meta {
    padding-left: 4px;
  }
}
</style>

<style>
/* 抽屉里复用同一份详情组件，去掉 Element 默认内边距 */
.nav-drawer .el-drawer__body {
  padding: 0;
}
</style>
