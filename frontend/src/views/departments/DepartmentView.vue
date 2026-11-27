<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getDepartments, createDepartment, updateDepartment,
  deleteDepartment, createDepartmentAdmin,
  getDepartmentAccounts, getDepartmentCandidates,
  bindDepartmentAccount, unbindDepartmentAccount
} from '../../api/department'

const loading = ref(false)
const list = ref([])

const deptDialog = ref(false)
const deptForm = ref({ id: null, name: '', contact: '', category: 'ADMIN' })
const saving = ref(false)

// 机构分类（与官网「机构设置」栏目一致）。code 存库，label 展示；
// ENTERPRISE（校办企业）官网栏目为空但保留，企业挂牌后不用改代码
const CATEGORIES = [
  { code: 'PARTY', label: '党群机构' },
  { code: 'ADMIN', label: '行政机构' },
  { code: 'TEACHING', label: '教学机构' },
  { code: 'SUPPORT', label: '教辅机构' },
  { code: 'AFFILIATED', label: '附属机构' },
  { code: 'ENTERPRISE', label: '校办企业' }
]
const CATEGORY_TAG = {
  PARTY: 'danger', ADMIN: 'primary', TEACHING: 'success',
  SUPPORT: 'warning', AFFILIATED: 'info', ENTERPRISE: 'info'
}

const adminDialog = ref(false)
const adminForm = ref({ deptId: null, deptName: '', username: '', password: '' })

// 「账号」弹窗：列出本部门已绑定的账号，并可把已有账号加进来/移出去。
// 之前只能在用户管理页「改角色」时顺带选部门，部门页看不到"这个部门到底有谁"。
const accountsDialog = ref(false)
const accountsDept = ref({ id: null, name: '' })
const accounts = ref([])
const accountsLoading = ref(false)
const candidates = ref([])
const candidateLoading = ref(false)
const selectedCandidate = ref(null)

async function fetchList() {
  loading.value = true
  try {
    const res = await getDepartments()
    list.value = res.data || []
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  deptForm.value = { id: null, name: '', contact: '', category: 'ADMIN' }
  deptDialog.value = true
}

function openEdit(row) {
  deptForm.value = {
    id: row.id,
    name: row.name,
    contact: row.contact || '',
    category: row.category || 'ADMIN'
  }
  deptDialog.value = true
}

async function saveDept() {
  if (!deptForm.value.name.trim()) {
    ElMessage.warning('部门名不能为空')
    return
  }
  saving.value = true
  try {
    if (deptForm.value.id) {
      await updateDepartment(deptForm.value.id, deptForm.value)
      ElMessage.success('已保存')
    } else {
      await createDepartment(deptForm.value)
      ElMessage.success('部门已创建')
    }
    deptDialog.value = false
    await fetchList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function removeDept(row) {
  try {
    await ElMessageBox.confirm(
      `删除部门「${row.name}」？部门下还有文档或待解答问题时会被拒绝。`,
      '确认删除', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteDepartment(row.id)
    ElMessage.success('已删除')
    await fetchList()
  } catch (e) {
    // 拦截器已提示（含"先转移或关闭"的原因）
  }
}

function openCreateAdmin(row) {
  adminForm.value = { deptId: row.id, deptName: row.name, username: '', password: '' }
  adminDialog.value = true
}

/* ---------------- 部门账号 ---------------- */

async function openAccounts(row) {
  accountsDept.value = { id: row.id, name: row.name }
  accounts.value = []
  candidates.value = []
  selectedCandidate.value = null
  accountsDialog.value = true
  await Promise.all([loadAccounts(), loadCandidates('')])
}

async function loadAccounts() {
  accountsLoading.value = true
  try {
    const res = await getDepartmentAccounts(accountsDept.value.id)
    accounts.value = res.data || []
  } finally {
    accountsLoading.value = false
  }
}

async function loadCandidates(keyword) {
  candidateLoading.value = true
  try {
    const res = await getDepartmentCandidates(accountsDept.value.id, keyword || '')
    candidates.value = res.data || []
  } finally {
    candidateLoading.value = false
  }
}

async function doBind() {
  if (!selectedCandidate.value) {
    ElMessage.warning('先选择要加入的账号')
    return
  }
  try {
    await bindDepartmentAccount(accountsDept.value.id, selectedCandidate.value)
    ElMessage.success('已加入本部门')
    selectedCandidate.value = null
    await Promise.all([loadAccounts(), loadCandidates(''), fetchList()])
  } catch (e) {
    // 拦截器已提示（超管不归属部门 / 已在本部门）
  }
}

async function doUnbind(row) {
  try {
    await ElMessageBox.confirm(
      `把 ${row.username} 移出「${accountsDept.value.name}」？移出后它不再拥有本部门的文档与答疑范围。`,
      '确认移出', { type: 'warning' })
  } catch {
    return
  }
  try {
    await unbindDepartmentAccount(accountsDept.value.id, row.id)
    ElMessage.success('已移出')
    await Promise.all([loadAccounts(), loadCandidates(''), fetchList()])
  } catch (e) {
    // 拦截器已提示（部门管理员需先改角色）
  }
}

async function saveAdmin() {
  const f = adminForm.value
  if (!f.username.trim()) {
    ElMessage.warning('账号不能为空')
    return
  }
  if (!f.password || f.password.length < 8) {
    ElMessage.warning('密码至少 8 位，且需同时包含字母和数字')
    return
  }
  saving.value = true
  try {
    const res = await createDepartmentAdmin(f.deptId, {
      username: f.username.trim(), password: f.password
    })
    ElMessage.success(`账号 ${res.data} 已创建，交给该部门管理员使用`)
    adminDialog.value = false
    await fetchList()
  } catch (e) {
    // 拦截器已提示（部门已有管理员 / 用户名已存在）
  } finally {
    saving.value = false
  }
}

onMounted(fetchList)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="head-title">部门管理</h2>
        <p class="head-sub">为每个部门设置管理员与联系方式</p>
      </div>
      <el-button type="primary" @click="openCreate">新建部门</el-button>
    </div>

    <el-table :data="list" v-loading="loading" class="dept-table">
      <el-table-column label="分类" width="100">
        <template #default="{ row }">
          <el-tag :type="CATEGORY_TAG[row.category] || 'info'" size="small" effect="plain">
            {{ row.categoryLabel || row.category || '未分类' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="部门" min-width="160" />
      <el-table-column prop="contact" label="联系方式" min-width="140">
        <template #default="{ row }">{{ row.contact || '—' }}</template>
      </el-table-column>
      <el-table-column label="管理员账号" min-width="160">
        <template #default="{ row }">
          <template v-if="row.adminName">
            <span class="mono">{{ row.adminName }}</span>
            <span v-if="row.adminCount > 1" class="more">等 {{ row.adminCount }} 个</span>
          </template>
          <el-tag v-else type="warning" size="small">未创建</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="documentCount" label="文档数" width="90" align="center" />
      <el-table-column prop="pendingCount" label="待解答" width="90" align="center">
        <template #default="{ row }">
          <el-badge v-if="row.pendingCount > 0" :value="row.pendingCount" type="danger">
            <span class="mono">{{ row.pendingCount }}</span>
          </el-badge>
          <span v-else class="mono">0</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="310" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :type="row.adminName ? 'default' : 'primary'" plain
                     @click="openCreateAdmin(row)">{{ row.adminName ? '加账号' : '建管理员' }}</el-button>
          <el-button size="small" plain @click="openAccounts(row)">账号</el-button>
          <el-button size="small" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" type="danger" plain @click="removeDept(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="deptDialog" :title="deptForm.id ? '编辑部门' : '新建部门'" width="420px">
      <el-form label-width="70px">
        <el-form-item label="部门名" required>
          <el-input v-model="deptForm.name" maxlength="100" placeholder="如：教务处" />
        </el-form-item>
        <el-form-item label="分类" required>
          <el-select v-model="deptForm.category" style="width: 100%">
            <el-option v-for="c in CATEGORIES" :key="c.code" :value="c.code" :label="c.label" />
          </el-select>
        </el-form-item>
        <el-form-item label="联系方式">
          <el-input v-model="deptForm.contact" maxlength="100"
                    placeholder="电话 / 办公地点（可选，展示给学生）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deptDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveDept">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="adminDialog" title="创建部门管理员" width="440px">
      <p class="note" style="margin-bottom:12px">
        为「{{ adminForm.deptName }}」创建专用账号。一个部门可以有多个账号（多人轮值时
        每人一个，审计日志能区分操作人）。密码用后转交部门，建议对方登录后自行修改。
      </p>
      <el-form label-width="70px">
        <el-form-item label="账号" required>
          <el-input v-model="adminForm.username" maxlength="50" placeholder="如：jwc_admin" />
        </el-form-item>
        <el-form-item label="初始密码" required>
          <el-input v-model="adminForm.password" type="password" show-password
                    placeholder="≥8 位，含字母和数字" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adminDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveAdmin">创建</el-button>
      </template>
    </el-dialog>

    <!-- 部门账号：看清本部门有谁，把已有账号加进来 / 移出去。
         之前这一步只能去用户管理「改角色」里顺带选部门，部门页是盲的。 -->
    <el-dialog v-model="accountsDialog" :title="`部门账号 · ${accountsDept.name}`" width="580px">
      <p class="note" style="margin-bottom:12px">
        部门归属决定数据范围：部门管理员只能管理本部门上传的文档、回答本部门的问题。
        其他角色绑定部门只作归属标记，便于统计与交接。
      </p>

      <el-table :data="accounts" v-loading="accountsLoading" size="small" border>
        <el-table-column label="账号" min-width="130">
          <template #default="{ row }"><span class="mono">{{ row.username }}</span></template>
        </el-table-column>
        <el-table-column label="角色" width="130">
          <template #default="{ row }">{{ row.roleLabel || row.roleName }}</template>
        </el-table-column>
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="86" align="center">
          <template #default="{ row }">
            <el-button size="small" text type="danger"
                       :disabled="row.roleName === 'DEPT_ADMIN'"
                       :title="row.roleName === 'DEPT_ADMIN'
                         ? '部门管理员没有部门会被拒掉全部文档权限，请先去用户管理改角色'
                         : ''"
                       @click="doUnbind(row)">移出</el-button>
          </template>
        </el-table-column>
      </el-table>
      <p v-if="!accountsLoading && !accounts.length" class="accounts-blank">
        这个部门还没有绑定账号。可以用下面的搜索把已有账号加进来。
      </p>

      <div class="bind-row">
        <el-select v-model="selectedCandidate" filterable remote clearable
                   :remote-method="loadCandidates" :loading="candidateLoading"
                   placeholder="搜索账号名，加入本部门" style="flex:1">
          <el-option v-for="c in candidates" :key="c.id" :value="c.id"
                     :label="`${c.username} · ${c.roleLabel || c.roleName}${c.departmentName ? '（现属 ' + c.departmentName + '）' : ''}`" />
        </el-select>
        <el-button type="primary" @click="doBind">加入本部门</el-button>
      </div>
      <p class="note" style="margin:8px 0 0">
        超级管理员不出现在候选里：它是全局视角，不归属任何部门。
      </p>

      <template #footer>
        <el-button @click="accountsDialog = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.dept-table { border-radius: 10px; }
.mono { font-family: 'JetBrains Mono', Consolas, monospace; font-size: 13px; }
.more { margin-left: 6px; font-size: 11.5px; color: var(--el-text-color-secondary); }
.accounts-blank {
  margin: 10px 0 0;
  font-size: 12.5px;
  color: var(--el-text-color-secondary);
}
.bind-row { display: flex; gap: 8px; margin-top: 14px; }
</style>
