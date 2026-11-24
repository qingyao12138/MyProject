<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listUsers, createUser, setUserStatus, resetUserPassword } from '../../api/user'
import { getDepartments } from '../../api/department'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const ROLE_LABEL = {
  STUDENT: '学生', TEACHER: '教师', REVIEWER: '审核员',
  DEPT_ADMIN: '部门管理员', AUDITOR: '观察员', ADMIN: '超级管理员'
}
const ROLE_TAG = {
  STUDENT: 'info', TEACHER: 'success', REVIEWER: 'warning',
  DEPT_ADMIN: 'primary', AUDITOR: 'info', ADMIN: 'danger'
}

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const roleFilter = ref(null)

const departments = ref([])

const createDialog = ref(false)
const form = ref({ username: '', password: '', role: 'STUDENT', departmentId: null })
const saving = ref(false)
const needDepartment = computed(() => form.value.role === 'DEPT_ADMIN')

async function fetchList() {
  loading.value = true
  try {
    const params = { page: page.value, size: size.value }
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    if (roleFilter.value) params.role = roleFilter.value
    const res = await listUsers(params)
    list.value = res.data.records || []
    total.value = res.data.total || 0
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

async function loadDepartments() {
  if (departments.value.length) return
  try {
    const res = await getDepartments()
    departments.value = res.data || []
  } catch (e) {
    console.error(e)
  }
}

function search() {
  page.value = 1
  fetchList()
}

function openCreate() {
  form.value = { username: '', password: '', role: 'STUDENT', departmentId: null }
  loadDepartments()
  createDialog.value = true
}

async function save() {
  const f = form.value
  if (!f.username.trim()) {
    ElMessage.warning('账号不能为空')
    return
  }
  if (!f.password || f.password.length < 8) {
    ElMessage.warning('密码至少 8 位，且需同时包含字母和数字')
    return
  }
  if (f.role === 'DEPT_ADMIN' && !f.departmentId) {
    ElMessage.warning('部门管理员必须选择部门')
    return
  }
  if (f.role === 'ADMIN') {
    // 测评 SEC-16：创建超管是最高破坏力的账号操作，至少加一道显式确认，
    // 避免误点下拉就把"全权限账号"建出去
    try {
      await ElMessageBox.confirm(
        `即将创建超级管理员「${f.username.trim()}」，该账号拥有全部权限（含用户与权限管理）。确认创建？`,
        '高权限操作', { type: 'warning', confirmButtonText: '确认创建', cancelButtonText: '取消' })
    } catch (e) {
      return
    }
  }
  saving.value = true
  try {
    await createUser({
      username: f.username.trim(),
      password: f.password,
      role: f.role,
      departmentId: f.role === 'DEPT_ADMIN' ? f.departmentId : null
    })
    ElMessage.success('账号已创建')
    createDialog.value = false
    await fetchList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  if (next === 0) {
    try {
      await ElMessageBox.confirm(
        `禁用「${row.username}」后该账号无法登录（已有登录状态最多持续到 token 过期）。`,
        '确认禁用', { type: 'warning' })
    } catch {
      return
    }
  }
  try {
    await setUserStatus(row.id, next)
    ElMessage.success(next === 1 ? '已启用' : '已禁用')
    await fetchList()
  } catch (e) {
    // 拦截器已提示（不能禁自己 / 不能禁最后一个超管）
  }
}

async function resetPassword(row) {
  try {
    await ElMessageBox.confirm(
      `重置「${row.username}」的密码？新密码只显示一次，旧密码立即失效。`,
      '重置密码', { type: 'warning' })
  } catch {
    return
  }
  try {
    const res = await resetUserPassword(row.id)
    await ElMessageBox.alert(
      `临时密码：${res.data.password}`,
      '已重置（只显示这一次）',
      { confirmButtonText: '我已记下', type: 'success' })
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(fetchList)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>用户管理</h2>
        <p class="tip">
          学生自行注册；教师、审核员、观察员、部门管理员在这里创建。
          禁用解决"人走了账号还在"，重置密码解决"密码忘了"。
        </p>
      </div>
      <el-button type="primary" @click="openCreate">新建账号</el-button>
    </div>

    <div class="toolbar">
      <el-input v-model="keyword" placeholder="搜索用户名" clearable style="width: 220px"
                @keyup.enter="search" @clear="search" />
      <el-select v-model="roleFilter" placeholder="全部角色" clearable style="width: 160px"
                 @change="search">
        <el-option v-for="(label, key) in ROLE_LABEL" :key="key" :value="key" :label="label" />
      </el-select>
    </div>

    <el-table :data="list" v-loading="loading">
      <el-table-column prop="username" label="账号" min-width="140">
        <template #default="{ row }">
          <span class="mono">{{ row.username }}</span>
          <el-tag v-if="row.id === userStore.userInfo?.id" size="small" type="info"
                  style="margin-left:6px">我</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="角色" width="130">
        <template #default="{ row }">
          <el-tag :type="ROLE_TAG[row.roleName] || 'info'" size="small">
            {{ ROLE_LABEL[row.roleName] || row.roleName || '—' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="部门" min-width="120">
        <template #default="{ row }">{{ row.departmentName || '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" min-width="150">
        <template #default="{ row }">{{ (row.createTime || '').replace('T', ' ').slice(0, 16) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="toggleStatus(row)">
            {{ row.status === 1 ? '禁用' : '启用' }}
          </el-button>
          <el-button size="small" type="warning" plain @click="resetPassword(row)">重置密码</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      class="pager" background layout="prev, pager, next, total"
      :total="total" :page-size="size" :current-page="page"
      @current-change="(p) => { page = p; fetchList() }" />

    <el-dialog v-model="createDialog" title="新建账号" width="460px">
      <el-form label-width="80px">
        <el-form-item label="账号" required>
          <el-input v-model="form.username" maxlength="50" placeholder="登录名，如 teacher_zhang" />
        </el-form-item>
        <el-form-item label="初始密码" required>
          <el-input v-model="form.password" type="password" show-password
                    placeholder="≥8 位，含字母和数字" />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="form.role" style="width: 100%">
            <el-option v-for="(label, key) in ROLE_LABEL" :key="key" :value="key" :label="label" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="needDepartment" label="所属部门" required>
          <el-select v-model="form.departmentId" filterable style="width: 100%"
                     placeholder="选择部门（部门管理员必须绑定）">
            <el-option v-for="d in departments" :key="d.id" :value="d.id" :label="d.name" />
          </el-select>
        </el-form-item>
      </el-form>
      <p class="form-tip">
        教师可上传资料（待审核）并只读知识库；审核员负责审核/上下架；观察员只能查看统计数据。
      </p>
      <template #footer>
        <el-button @click="createDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page { padding: 20px 24px; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; margin-bottom: 14px; }
.page-head h2 { margin: 0 0 6px; font-size: 18px; }
.tip { margin: 0; font-size: 12.5px; color: var(--el-text-color-secondary); line-height: 1.6; max-width: 620px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 12px; }
.mono { font-family: 'JetBrains Mono', Consolas, monospace; font-size: 13px; }
.form-tip { margin: 0 0 4px 80px; font-size: 11.5px; color: var(--el-text-color-secondary); line-height: 1.6; }
.pager { margin-top: 16px; display: flex; justify-content: center; }
</style>
