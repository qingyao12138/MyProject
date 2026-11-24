<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getDepartments, createDepartment, updateDepartment,
  deleteDepartment, createDepartmentAdmin
} from '../../api/department'

const loading = ref(false)
const list = ref([])

const deptDialog = ref(false)
const deptForm = ref({ id: null, name: '', contact: '' })
const saving = ref(false)

const adminDialog = ref(false)
const adminForm = ref({ deptId: null, deptName: '', username: '', password: '' })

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
  deptForm.value = { id: null, name: '', contact: '' }
  deptDialog.value = true
}

function openEdit(row) {
  deptForm.value = { id: row.id, name: row.name, contact: row.contact || '' }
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
        <h2>部门管理</h2>
        <p class="tip">
          每个部门设一个管理员账号，负责解答本部门待解答问题、上传本部门资料。
          部门不存在时先创建部门，再为其创建账号。
        </p>
      </div>
      <el-button type="primary" @click="openCreate">新建部门</el-button>
    </div>

    <el-table :data="list" v-loading="loading" class="dept-table">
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
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :type="row.adminName ? 'default' : 'primary'" plain
                     @click="openCreateAdmin(row)">{{ row.adminName ? '加账号' : '建管理员' }}</el-button>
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
      <p class="tip" style="margin-bottom:12px">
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
  </div>
</template>

<style scoped>
.page { padding: 20px 24px; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 16px; gap: 16px; }
.page-head h2 { margin: 0 0 6px; font-size: 18px; }
.tip { margin: 0; font-size: 12.5px; color: var(--el-text-color-secondary); line-height: 1.6; }
.dept-table { border-radius: 10px; }
.mono { font-family: 'JetBrains Mono', Consolas, monospace; font-size: 13px; }
.more { margin-left: 6px; font-size: 11.5px; color: var(--el-text-color-secondary); }
</style>
