<template>
  <div class="page">
    <header class="page-head">
      <div>
        <p class="eyebrow">Service guide</p>
        <h2 class="head-title">办事导航</h2>
        <p class="head-sub">校园事务一次看全：办理部门、所需材料、步骤与联系方式。</p>
      </div>

      <div class="panel-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索办事事项…"
          clearable
          class="search"
          @keyup.enter="fetchList"
          @clear="fetchList"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-button v-if="userStore.isAdmin()" type="primary" @click="showAddDialog">
          <el-icon class="btn-icon"><Plus /></el-icon>
          添加事项
        </el-button>
      </div>
    </header>

    <div v-if="navigationList.length" v-loading="loading" class="grid">
      <article v-for="(item, i) in navigationList" :key="item.id" class="item">
        <div class="item-top">
          <span class="mono item-no">{{ String(i + 1).padStart(2, '0') }}</span>
          <span class="chip">{{ item.department || '未标注部门' }}</span>
          <span v-if="parseMaterials(item.materials).length" class="item-count mono">
            {{ parseMaterials(item.materials).length }} 项材料
          </span>
        </div>

        <h3>{{ item.title }}</h3>

        <ol class="steps">
          <li v-for="(step, si) in previewSteps(item.steps)" :key="si">{{ step }}</li>
          <li v-if="parseSteps(item.steps).length > 3" class="steps-more">
            还有 {{ parseSteps(item.steps).length - 3 }} 步
          </li>
        </ol>

        <div class="item-foot">
          <span class="mono item-contact">{{ item.contact || '联系方式待补' }}</span>
          <span class="item-open">
            查看流程
            <el-icon :size="12"><Right /></el-icon>
          </span>
        </div>

        <button
          type="button"
          class="item-hit"
          :aria-label="`查看 ${item.title} 的完整流程`"
          @click="showDetail(item)"
        ></button>
      </article>
    </div>

    <div v-else-if="!loading" class="panel">
      <div class="blank">
        暂无办事事项数据。直接到「问答」里提问即可，比如「宿舍报修找谁」「补办校园卡要多少钱」，
        答案会从知识库原文里带出处给出。
      </div>
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" :title="currentItem?.title" size="480px" direction="rtl">
      <div v-if="currentItem" class="detail">
        <div class="detail-facts">
          <div>
            <span class="fact-label">办理部门</span>
            <span class="fact-value">{{ currentItem.department || '—' }}</span>
          </div>
          <div>
            <span class="fact-label">联系方式</span>
            <span class="fact-value">{{ currentItem.contact || '—' }}</span>
          </div>
          <div>
            <span class="fact-label">信息来源</span>
            <span class="fact-value">{{ currentItem.source || '—' }}</span>
          </div>
        </div>

        <section class="detail-block">
          <h4>办理步骤</h4>
          <ol class="detail-steps">
            <li v-for="(step, i) in parseSteps(currentItem.steps)" :key="i">
              <span class="step-no mono">{{ String(i + 1).padStart(2, '0') }}</span>
              <span class="step-text">{{ step }}</span>
            </li>
          </ol>
        </section>

        <section class="detail-block">
          <h4>所需材料</h4>
          <ul v-if="parseMaterials(currentItem.materials).length" class="materials">
            <li v-for="(m, i) in parseMaterials(currentItem.materials)" :key="i">
              <el-icon :size="12"><Check /></el-icon>
              {{ m }}
            </li>
          </ul>
          <p v-else class="muted">未标注材料清单。</p>
        </section>

        <div class="detail-actions">
          <el-button
            v-if="userStore.isAdmin()"
            type="danger"
            plain
            class="danger-btn"
            @click="handleDelete(currentItem.id)"
          >
            删除该事项
          </el-button>
          <el-button type="primary" plain @click="askAbout(currentItem)">
            就这个流程提问
          </el-button>
          <el-button @click="detailVisible = false">关闭</el-button>
        </div>
      </div>
    </el-drawer>

    <!-- 添加对话框 -->
    <el-dialog v-model="addVisible" title="添加办事事项" width="600">
      <el-form :model="addForm" label-width="90px">
        <el-form-item label="事项名称" required>
          <el-input v-model="addForm.title" placeholder="例如：校园卡补办" />
        </el-form-item>
        <el-form-item label="办理部门">
          <el-input v-model="addForm.department" placeholder="例如：学生服务中心" />
        </el-form-item>
        <el-form-item label="联系方式">
          <el-input v-model="addForm.contact" placeholder="例如：行政楼 102 / 0571-xxxxxxxx" />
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
        <el-form-item label="信息来源">
          <el-input v-model="addForm.source" placeholder="例如：学生手册 2024 版" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" @click="handleAdd">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Right, Plus, Check } from '@element-plus/icons-vue'
import { getNavigationList, addNavigation, deleteNavigation } from '../../api/navigation'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
const router = useRouter()

const loading = ref(false)
const keyword = ref('')
const navigationList = ref([])
const detailVisible = ref(false)

/**
 * 带着事项名去问答页。
 * 不再替用户把问题写全：导航里有步骤和材料，但"我要问什么"只有用户知道
 * （是问材料、问地点，还是问能不能代办），预填一个半成品反而要删。
 * 只把事项名带过去拼成一句完整问句，用户可以直接发，也可以接着改。
 */
function askAbout(item) {
  if (!item) return
  detailVisible.value = false
  router.push({ path: '/chat', query: { q: `办理「${item.title}」需要什么材料和流程？` } })
}
const addVisible = ref(false)
const currentItem = ref(null)

const addForm = reactive({
  title: '',
  department: '',
  contact: '',
  steps: '',
  materials: '',
  source: ''
})

onMounted(() => {
  fetchList()
})

async function fetchList() {
  loading.value = true
  try {
    const res = await getNavigationList(keyword.value)
    navigationList.value = res.data
  } catch (error) {
    console.error('获取列表失败', error)
  } finally {
    loading.value = false
  }
}

function parseLines(text) {
  if (!text) return []
  return String(text)
    .split(/\r?\n/)
    .map((line) => line.replace(/^\s*\d+\s*[.、)．]\s*/, '').trim())
    .filter(Boolean)
}

function parseSteps(steps) {
  return parseLines(steps)
}

function parseMaterials(materials) {
  return parseLines(materials)
}

function previewSteps(steps) {
  return parseSteps(steps).slice(0, 3)
}

function showDetail(item) {
  currentItem.value = item
  detailVisible.value = true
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
  if (!addForm.title) {
    ElMessage.error('请输入事项名称')
    return
  }
  try {
    await addNavigation(addForm)
    ElMessage.success('添加成功')
    addVisible.value = false
    fetchList()
  } catch (error) {
    console.error('添加失败', error)
  }
}

async function handleDelete(id) {
  try {
    await ElMessageBox.confirm('删除后该事项将从导航中移除，确定继续？', '删除事项', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
    await deleteNavigation(id)
    ElMessage.success('删除成功')
    detailVisible.value = false
    fetchList()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('删除失败', error)
    }
  }
}
</script>

<style scoped>
.search {
  width: 240px;
}

.btn-icon {
  margin-right: 4px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  min-height: 80px;
}

.item {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 18px 20px 16px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  box-shadow: var(--shadow-1);
  transition: transform 0.2s cubic-bezier(0.22, 1, 0.36, 1), border-color 0.2s ease,
    box-shadow 0.2s ease;
}

.item:hover {
  transform: translateY(-2px);
  border-color: #c9ded6;
  box-shadow: 0 14px 30px -22px rgba(23, 32, 29, 0.55);
}

.item-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.item-no {
  color: #b6beb8;
  font-size: 11px;
  letter-spacing: 0.1em;
}

.item-count {
  margin-left: auto;
  font-size: 10.5px;
  color: #a3aca6;
  letter-spacing: 0.04em;
}

.item h3 {
  font-size: 17px;
  font-weight: 600;
  letter-spacing: -0.005em;
}

.steps {
  list-style: none;
  counter-reset: step;
  margin-top: 12px;
  flex: 1;
}

.steps li {
  position: relative;
  counter-increment: step;
  padding-left: 22px;
  margin-bottom: 7px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ink-2);
}

.steps li::before {
  content: counter(step);
  position: absolute;
  left: 0;
  top: 2px;
  width: 15px;
  height: 15px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  border: 1px solid var(--line-strong);
  font-family: var(--font-mono);
  font-size: 9px;
  color: #97a19b;
}

.steps .steps-more {
  padding-left: 22px;
  font-size: 12px;
  color: #a3aca6;
}

.steps .steps-more::before {
  content: '···';
  border-color: transparent;
  letter-spacing: -1px;
}

.item-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.item-contact {
  font-size: 11px;
  color: #a3aca6;
  letter-spacing: 0.03em;
}

.item-open {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--brand);
  font-weight: 500;
}

.item-hit {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  border: none;
  background: transparent;
  border-radius: var(--r-lg);
  cursor: pointer;
}

.item-hit:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

/* 抽屉 */
.detail-facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--line);
}

.detail-facts > div:last-child {
  grid-column: 1 / -1;
}

.fact-label {
  display: block;
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: #a3aca6;
  margin-bottom: 3px;
}

.fact-value {
  font-size: 13.5px;
  color: var(--ink);
}

.detail-block {
  margin-top: 24px;
}

.detail-block h4 {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
  margin-bottom: 12px;
  letter-spacing: 0.02em;
}

.detail-steps {
  list-style: none;
}

.detail-steps li {
  display: flex;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px dashed var(--line);
}

.detail-steps li:last-child {
  border-bottom: none;
}

.step-no {
  color: var(--brand);
  font-size: 11px;
  padding-top: 2px;
  letter-spacing: 0.06em;
}

.step-text {
  font-size: 13.5px;
  line-height: 1.75;
  color: var(--ink-2);
}

.materials {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.materials li {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  color: var(--ink-2);
}

.materials .el-icon {
  color: var(--brand);
}

.detail-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 32px;
  padding-top: 18px;
  border-top: 1px solid var(--line);
}

.danger-btn {
  margin-right: auto;
}

@media (max-width: 900px) {
  .grid {
    grid-template-columns: 1fr;
  }
  .search {
    width: 100%;
  }
  .panel-actions {
    width: 100%;
    flex-wrap: wrap;
  }
}
</style>
