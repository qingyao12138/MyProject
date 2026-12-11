<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listPermissions, getRolePermissions, updateRolePermissions, resetRolePermissions,
  getUserPermissions, updateUserPermissions
} from '../../api/permission'
import { listRoles, createRole, updateRole, deleteRole } from '../../api/role'
import { listUsers } from '../../api/user'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const tab = ref('roles')
// 三个标签各要一个权限点，有哪个才显示哪个（后端同路径上还会再拦一次）
const canRoleMatrix = computed(() => userStore.has('permission:manage'))
const canAssign = computed(() => userStore.has('permission:assign'))
const canManageRoles = computed(() => userStore.has('role:manage'))
const loading = ref(false)
const permissions = ref([])
const roles = ref([])
// 角色目录（中文名/说明/账号数/权限数），与权限矩阵接口是两套数据，合并展示
const roleCatalog = ref([])
const roleLoading = ref(false)
// role -> 当前编辑中的权限码数组（不直接改接口返回对象，取消时可丢弃）
const roleDraft = reactive({})
const savingRoles = ref(false)

/* ---------------- 角色权限 ---------------- */

/** 当前正在看的角色。矩阵改成「左列表 + 右面板」后，一次只编辑一个角色的权限 */
const activeRole = ref('')

const activeRoleData = computed(
  () => roles.value.find((r) => r.role === activeRole.value) || null
)

/** 角色目录里的说明与账号数（/admin/roles 才有，权限矩阵接口不带） */
const catalogMap = computed(() => {
  const map = {}
  roleCatalog.value.forEach((r) => {
    map[r.name] = r
  })
  return map
})
const activeRoleMeta = computed(() => catalogMap.value[activeRole.value] || null)

function has(role, code) {
  const target = roles.value.find((r) => r.role === role)
  // 超级管理员恒有全部：库里即使少一条（新增权限点后没重跑种子），展示上也必须是全选
  if (target && !target.editable) return true
  return (roleDraft[role] || []).includes(code)
}

function toggle(role, code, checked) {
  const list = roleDraft[role] || (roleDraft[role] = [])
  const idx = list.indexOf(code)
  if (checked && idx < 0) list.push(code)
  if (!checked && idx >= 0) list.splice(idx, 1)
}

/** 一行里除了勾选框，点哪儿都能切换；勾选框自己会触发 change，这里要跳过 */
function onPermClick(event, code) {
  if (!activeRoleData.value?.editable) return
  if (event.target.closest('.el-checkbox')) return
  toggle(activeRole.value, code, !has(activeRole.value, code))
}

function roleCount(role) {
  const target = roles.value.find((r) => r.role === role)
  if (target && !target.editable) return permissions.value.length
  return (roleDraft[role] || []).length
}

function groupCount(group) {
  const codes = roleDraft[activeRole.value] || []
  const editable = activeRoleData.value?.editable
  return group.items.filter((p) => !editable || codes.includes(p.code)).length
}

/** 整组全选 / 清空：一次改一整个模块，比逐条勾 13 项省事 */
function toggleGroup(group, on) {
  const role = activeRole.value
  if (!activeRoleData.value?.editable) return
  const next = new Set(roleDraft[role] || [])
  group.items.forEach((p) => (on ? next.add(p.code) : next.delete(p.code)))
  roleDraft[role] = [...next]
}

function isDirty(role) {
  const original = roles.value.find((r) => r.role === role)
  if (!original) return false
  const a = [...(roleDraft[role] || [])].sort().join(',')
  const b = [...original.permissions].sort().join(',')
  return a !== b
}

const dirtyRoles = computed(() => roles.value.filter((r) => r.editable && isDirty(r.role)))

async function fetchRoles() {
  const res = await getRolePermissions()
  roles.value = res.data || []
  roles.value.forEach((r) => {
    roleDraft[r.role] = [...r.permissions]
  })
  // 选中的角色被删掉（或首次加载）时，落到第一个角色上，右侧不留空白
  if (!roles.value.some((r) => r.role === activeRole.value)) {
    activeRole.value = roles.value[0]?.role || ''
  }
}

async function saveAllRoles() {
  const changed = dirtyRoles.value
  if (!changed.length) {
    ElMessage.info('没有改动')
    return
  }
  savingRoles.value = true
  try {
    for (const r of changed) {
      await updateRolePermissions(r.role, roleDraft[r.role])
    }
    ElMessage.success(`已保存 ${changed.length} 个角色的权限`)
    await fetchRoles()
    // 自己可能就在被改的角色里（超级管理员以外的账号被授予了权限配置能力），
    // 拉一次 /user/info 让菜单立即跟着变
    await userStore.fetchUserInfo()
  } catch (e) {
    // 拦截器已提示
  } finally {
    savingRoles.value = false
  }
}

async function resetRole(role) {
  try {
    await ElMessageBox.confirm(
      `把「${roleLabel(role)}」的权限恢复为系统预设？该角色下的账号会立即按预设生效。`,
      '恢复默认权限', { type: 'warning', confirmButtonText: '恢复', cancelButtonText: '取消' })
  } catch (e) {
    return
  }
  try {
    await resetRolePermissions(role)
    ElMessage.success('已恢复默认')
    await fetchRoles()
    await userStore.fetchUserInfo()
  } catch (e) {
    // 拦截器已提示
  }
}

function roleLabel(role) {
  return roles.value.find((r) => r.role === role)?.roleLabel || role
}

/* ---------------- 账号权限 ---------------- */

const users = ref([])
const userTotal = ref(0)
const userLoading = ref(false)
const userQuery = reactive({ keyword: '', page: 1, size: 10 })

const userDialog = ref(false)
const currentUser = ref(null)
const checkedCodes = ref([])
const savingUser = ref(false)
const userLoadingDetail = ref(false)

const groupedPermissions = computed(() => {
  const groups = []
  const index = {}
  permissions.value.forEach((p) => {
    if (!index[p.module]) {
      index[p.module] = { module: p.module, moduleName: p.moduleName, items: [] }
      groups.push(index[p.module])
    }
    index[p.module].items.push(p)
  })
  return groups
})

async function fetchUsers() {
  userLoading.value = true
  try {
    const res = await listUsers({
      keyword: userQuery.keyword || undefined,
      page: userQuery.page,
      size: userQuery.size
    })
    users.value = res.data?.records || []
    userTotal.value = res.data?.total || 0
  } catch (e) {
    // 拦截器已提示
  } finally {
    userLoading.value = false
  }
}

function searchUsers() {
  userQuery.page = 1
  fetchUsers()
}

async function openUser(row) {
  currentUser.value = null
  checkedCodes.value = []
  userDialog.value = true
  userLoadingDetail.value = true
  try {
    const res = await getUserPermissions(row.id)
    currentUser.value = res.data
    checkedCodes.value = [...(res.data.effective || [])]
  } catch (e) {
    userDialog.value = false
  } finally {
    userLoadingDetail.value = false
  }
}

function userHas(code) {
  return checkedCodes.value.includes(code)
}

function toggleUserPermission(code, checked) {
  const idx = checkedCodes.value.indexOf(code)
  if (checked && idx < 0) checkedCodes.value.push(code)
  if (!checked && idx >= 0) checkedCodes.value.splice(idx, 1)
}

function inherited(code) {
  return (currentUser.value?.rolePermissions || []).includes(code)
}

function grantState(code) {
  const inRole = inherited(code)
  const on = userHas(code)
  if (inRole && on) return { text: '角色继承', type: 'info' }
  if (inRole && !on) return { text: '已收回', type: 'danger' }
  if (!inRole && on) return { text: '额外授予', type: 'success' }
  return null
}

const userDirty = computed(() => {
  if (!currentUser.value) return false
  const role = new Set(currentUser.value.rolePermissions || [])
  const original = new Set(currentUser.value.effective || [])
  if (original.size !== checkedCodes.value.length) return true
  return checkedCodes.value.some((c) => !original.has(c))
})

async function saveUser() {
  if (!currentUser.value) return
  const roleSet = new Set(currentUser.value.rolePermissions || [])
  const granted = checkedCodes.value.filter((c) => !roleSet.has(c))
  const revoked = [...roleSet].filter((c) => !checkedCodes.value.includes(c))
  savingUser.value = true
  try {
    await updateUserPermissions(currentUser.value.userId, granted, revoked)
    ElMessage.success('账号权限已保存，下一次请求即生效')
    userDialog.value = false
    await userStore.fetchUserInfo()
  } catch (e) {
    // 拦截器已提示
  } finally {
    savingUser.value = false
  }
}

function clearOverrides() {
  if (!currentUser.value) return
  checkedCodes.value = [...(currentUser.value.rolePermissions || [])]
}

/* ---------------- 角色管理（新增/改名/删除） ---------------- */

const roleDialog = ref(false)
const roleSaving = ref(false)
const roleForm = reactive({ name: '', label: '', description: '', copyFrom: '' })
const renameDialog = ref(false)
const renameForm = reactive({ name: '', label: '', description: '' })

async function loadRoleCatalog() {
  roleLoading.value = true
  try {
    const res = await listRoles()
    roleCatalog.value = res.data || []
  } catch (e) {
    console.error(e)
  } finally {
    roleLoading.value = false
  }
}

function openCreateRole() {
  Object.assign(roleForm, { name: '', label: '', description: '', copyFrom: '' })
  roleDialog.value = true
}

async function saveRole() {
  if (!roleForm.name.trim()) {
    ElMessage.warning('请填角色名（大写字母/数字/下划线）')
    return
  }
  if (!roleForm.label.trim()) {
    ElMessage.warning('请填中文名')
    return
  }
  roleSaving.value = true
  try {
    await createRole({
      name: roleForm.name.trim().toUpperCase(),
      label: roleForm.label.trim(),
      description: roleForm.description.trim(),
      copyFrom: roleForm.copyFrom || null
    })
    ElMessage.success('角色已创建，可在「角色权限」里继续调整权限')
    roleDialog.value = false
    await Promise.all([loadRoleCatalog(), fetchRoles()])
  } catch (e) {
    // 拦截器已提示
  } finally {
    roleSaving.value = false
  }
}

function openRename(row) {
  Object.assign(renameForm, { name: row.name, label: row.label, description: row.description || '' })
  renameDialog.value = true
}

async function saveRename() {
  if (!renameForm.label.trim()) {
    ElMessage.warning('中文名不能为空')
    return
  }
  roleSaving.value = true
  try {
    await updateRole(renameForm.name, {
      label: renameForm.label.trim(),
      description: renameForm.description.trim()
    })
    ElMessage.success('已保存')
    renameDialog.value = false
    await Promise.all([loadRoleCatalog(), fetchRoles()])
  } catch (e) {
    // 拦截器已提示
  } finally {
    roleSaving.value = false
  }
}

async function removeRole(row) {
  try {
    await ElMessageBox.confirm(
      `删除角色「${row.label}（${row.name}）」？该角色的权限配置会一并清除，此操作不可撤销。`,
      '删除角色', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    await deleteRole(row.name)
    ElMessage.success('已删除')
    await Promise.all([loadRoleCatalog(), fetchRoles()])
  } catch (e) {
    // 拦截器已提示（内置角色 / 还有账号在用）
  }
}

/* ---------------- 初始化 ---------------- */

onMounted(async () => {
  // 只有「账号权限」或「角色维护」权限的人进不来第一个标签，落到他有权的那个
  if (tab.value === 'roles' && !canRoleMatrix.value) {
    tab.value = canManageRoles.value ? 'role-admin' : canAssign.value ? 'users' : 'catalog'
  }
  loading.value = true
  try {
    const [perms] = await Promise.all([listPermissions(), fetchRoles(), fetchUsers()])
    await loadRoleCatalog()
    permissions.value = perms.data || []
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="head-title">权限配置</h2>
      </div>
      <el-tag type="warning" effect="plain">改动即时生效</el-tag>
    </div>

    <el-tabs v-model="tab">
      <!-- ================= 角色权限 ================= -->
      <el-tab-pane v-if="canRoleMatrix" label="角色权限" name="roles">
        <div class="toolbar">
          <span class="hint">
            左边选角色，右边改这个角色能做什么。超级管理员恒有全部权限、不可编辑（避免误配置把系统锁死）。
          </span>
          <div class="toolbar-right">
            <el-tag v-if="dirtyRoles.length" type="warning" effect="plain">
              {{ dirtyRoles.length }} 个角色待保存
            </el-tag>
            <el-button type="primary" :loading="savingRoles" :disabled="!dirtyRoles.length" @click="saveAllRoles">
              保存改动
            </el-button>
          </div>
        </div>

        <div v-loading="loading" class="role-workbench">
          <!-- 左：角色清单。角色再多也只是这一列变长，不会把表格挤爆 -->
          <aside class="role-rail">
            <div class="rail-head">
              <span class="rail-title">角色</span>
              <span class="rail-count">{{ roles.length }}</span>
            </div>
            <div class="rail-list">
              <button
                v-for="r in roles"
                :key="r.role"
                type="button"
                class="role-item"
                :class="{ 'is-active': r.role === activeRole, 'is-dirty': isDirty(r.role) }"
                @click="activeRole = r.role"
              >
                <span class="role-item-main">
                  <span class="role-item-label">{{ r.roleLabel }}</span>
                  <code class="role-item-code">{{ r.role }}</code>
                </span>
                <span class="role-item-meta">
                  <span v-if="isDirty(r.role)" class="dirty-dot" title="有未保存的改动"></span>
                  <span class="role-item-count">
                    {{ roleCount(r.role) }}<i>/{{ permissions.length }}</i>
                  </span>
                </span>
              </button>
            </div>
          </aside>

          <!-- 右：当前角色的权限，按模块分组 -->
          <section v-if="activeRoleData" class="role-panel">
            <header class="panel-head">
              <div class="panel-head-main">
                <h3 class="panel-title">{{ activeRoleData.roleLabel }}</h3>
                <p class="panel-sub">
                  <code class="code">{{ activeRoleData.role }}</code>
                  <span v-if="activeRoleMeta?.description">· {{ activeRoleMeta.description }}</span>
                  <span v-if="activeRoleMeta" class="panel-accounts">
                    {{ activeRoleMeta.userCount }} 个账号在用
                  </span>
                </p>
              </div>
              <div class="panel-actions">
                <el-tag v-if="activeRoleData.editable && isDirty(activeRoleData.role)" type="warning"
                        size="small" effect="plain">未保存</el-tag>
                <el-button v-if="activeRoleData.editable" size="small" @click="resetRole(activeRoleData.role)">
                  恢复默认
                </el-button>
              </div>
            </header>

            <p v-if="!activeRoleData.editable" class="panel-tip">
              超级管理员的权限由代码保证为全量，在这里只做展示。要限制某人，请给他换个角色。
            </p>

            <div class="panel-body">
              <div v-for="g in groupedPermissions" :key="g.module" class="perm-group">
                <div class="perm-group-head">
                  <span class="perm-group-name">{{ g.moduleName }}</span>
                  <span class="perm-group-count">{{ groupCount(g) }} / {{ g.items.length }}</span>
                  <span v-if="activeRoleData.editable" class="perm-group-ops">
                    <button type="button" class="mini-btn" @click="toggleGroup(g, true)">全选</button>
                    <button type="button" class="mini-btn" @click="toggleGroup(g, false)">清空</button>
                  </span>
                </div>

                <div class="perm-rows">
                  <div
                    v-for="p in g.items"
                    :key="p.code"
                    class="perm-row"
                    :class="{ 'is-on': has(activeRoleData.role, p.code), 'is-readonly': !activeRoleData.editable }"
                    @click="onPermClick($event, p.code)"
                  >
                    <el-checkbox
                      :model-value="has(activeRoleData.role, p.code)"
                      :disabled="!activeRoleData.editable"
                      @change="(v) => toggle(activeRoleData.role, p.code, v)"
                    />
                    <span class="perm-row-text">
                      <span class="perm-row-name">{{ p.name }}</span>
                      <span class="perm-row-desc">{{ p.description }}</span>
                    </span>
                    <code class="perm-row-code">{{ p.code }}</code>
                  </div>
                </div>
              </div>
            </div>
          </section>
        </div>
      </el-tab-pane>

      <!-- ================= 账号权限 ================= -->
      <el-tab-pane v-if="canAssign" label="账号权限" name="users">
        <div class="toolbar">
          <div class="search">
            <el-input
              v-model="userQuery.keyword"
              placeholder="搜索账号名"
              clearable
              style="width: 240px"
              @keyup.enter="searchUsers"
              @clear="searchUsers"
            />
            <el-button @click="searchUsers">搜索</el-button>
          </div>
          <span class="hint">在角色继承的基础上单独调整某个账号：可以多给，也可以收回。</span>
        </div>

        <el-table :data="users" v-loading="userLoading" border class="perm-table">
          <el-table-column prop="username" label="账号" min-width="140">
            <template #default="{ row }">
              <span class="mono">{{ row.username }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="roleName" label="角色" width="130">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.roleName || '—' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="departmentName" label="部门" width="160">
            <template #default="{ row }">{{ row.departmentName || '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
                {{ row.status === 1 ? '启用' : '禁用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="140" align="center">
            <template #default="{ row }">
              <el-button size="small" type="primary" plain @click="openUser(row)">
                配置权限
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager">
          <el-pagination
            v-model:current-page="userQuery.page"
            v-model:page-size="userQuery.size"
            :total="userTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="fetchUsers"
            @size-change="searchUsers"
          />
        </div>
      </el-tab-pane>

      <!-- ================= 角色管理 ================= -->
      <el-tab-pane v-if="canManageRoles" label="角色管理" name="role-admin">
        <div class="toolbar">
          <span class="hint">
            内置角色不可删除；自定义角色可以删，但还有账号在用时必须先改走这些人。
          </span>
          <el-button type="primary" @click="openCreateRole">新建角色</el-button>
        </div>

        <el-table :data="roleCatalog" v-loading="roleLoading" border size="small">
          <el-table-column label="角色" min-width="170">
            <template #default="{ row }">
              <div class="perm-name">{{ row.label }}</div>
              <code class="code">{{ row.name }}</code>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="88" align="center">
            <template #default="{ row }">
              <el-tag :type="row.builtin === 1 ? 'info' : 'success'" size="small">
                {{ row.builtin === 1 ? '内置' : '自定义' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="说明" min-width="150">
            <template #default="{ row }">{{ row.description || '—' }}</template>
          </el-table-column>
          <el-table-column prop="userCount" label="账号数" width="80" align="center" />
          <el-table-column prop="permissionCount" label="权限数" width="80" align="center" />
          <el-table-column label="操作" width="170" align="center">
            <template #default="{ row }">
              <el-button size="small" text @click="openRename(row)">改中文名</el-button>
              <el-button size="small" text type="danger" :disabled="row.builtin === 1"
                         @click="removeRole(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ================= 权限点说明 ================= -->
      <el-tab-pane label="权限点说明" name="catalog">
        <div v-for="g in groupedPermissions" :key="g.module" class="group">
          <h3 class="group-title">{{ g.moduleName }}</h3>
          <el-table :data="g.items" border size="small">
            <el-table-column label="权限" width="210">
              <template #default="{ row }">
                <div class="perm-name">{{ row.name }}</div>
                <code class="code">{{ row.code }}</code>
              </template>
            </el-table-column>
            <el-table-column prop="description" label="能做什么" min-width="300" />
          </el-table>
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新建角色 -->
    <el-dialog v-model="roleDialog" title="新建角色" width="460px">
      <el-form label-width="86px">
        <el-form-item label="角色名" required>
          <el-input v-model="roleForm.name" placeholder="大写字母/数字/下划线，如 LAB_ADMIN"
                    maxlength="20" @input="roleForm.name = roleForm.name.toUpperCase()" />
        </el-form-item>
        <el-form-item label="中文名" required>
          <el-input v-model="roleForm.label" placeholder="如 实验室管理员" maxlength="30" />
        </el-form-item>
        <el-form-item label="复制权限自">
          <el-select v-model="roleForm.copyFrom" clearable placeholder="可选：从已有角色复制，省去逐条勾选"
                     style="width: 100%">
            <el-option v-for="r in roleCatalog" :key="r.name" :value="r.name"
                       :label="`${r.label}（${r.permissionCount} 项权限）`" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="roleForm.description" placeholder="这个角色是干什么的（可选）"
                    maxlength="200" />
        </el-form-item>
      </el-form>
      <p class="note" style="margin: 0">
        角色名创建后不可修改——它是权限判定和审计日志里的稳定标识；中文名随时可改。
      </p>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" :loading="roleSaving" @click="saveRole">创建</el-button>
      </template>
    </el-dialog>

    <!-- 改中文名/说明 -->
    <el-dialog v-model="renameDialog" title="修改角色信息" width="440px">
      <el-form label-width="86px">
        <el-form-item label="角色名">
          <code class="code">{{ renameForm.name }}</code>
        </el-form-item>
        <el-form-item label="中文名" required>
          <el-input v-model="renameForm.label" maxlength="30" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="renameForm.description" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="renameDialog = false">取消</el-button>
        <el-button type="primary" :loading="roleSaving" @click="saveRename">保存</el-button>
      </template>
    </el-dialog>

    <!-- 账号权限配置对话框 -->
    <el-dialog v-model="userDialog" title="账号权限配置" width="720px" top="6vh">
      <div v-loading="userLoadingDetail">
        <template v-if="currentUser">
          <div class="user-head">
            <span class="mono big">{{ currentUser.username }}</span>
            <el-tag size="small" effect="plain">{{ currentUser.roleLabel }}</el-tag>
            <el-tag v-if="currentUser.departmentName" size="small" type="info" effect="plain">
              {{ currentUser.departmentName }}
            </el-tag>
            <el-tag v-if="!currentUser.editable" size="small" type="danger" effect="plain">
              超级管理员恒有全部权限
            </el-tag>
          </div>

          <p class="note" style="margin: 6px 0 12px">
            勾选=该账号拥有此能力。若角色本身已包含，取消勾选即「收回」；角色没有的，勾选即「额外授予」。
          </p>

          <div v-if="currentUser.editable" class="perm-list">
            <div v-for="g in groupedPermissions" :key="g.module" class="group-block">
              <div class="group-label">{{ g.moduleName }}</div>
              <div class="checks">
                <div v-for="p in g.items" :key="p.code" class="check-item">
                  <el-checkbox
                    :model-value="userHas(p.code)"
                    @change="(v) => toggleUserPermission(p.code, v)"
                  >
                    <span class="check-label">{{ p.name }}</span>
                  </el-checkbox>
                  <el-tag
                    v-if="grantState(p.code)"
                    size="small"
                    :type="grantState(p.code).type"
                    effect="plain"
                    class="state-tag"
                  >
                    {{ grantState(p.code).text }}
                  </el-tag>
                </div>
              </div>
            </div>
          </div>
          <el-alert
            v-else
            type="info"
            :closable="false"
            title="超级管理员的权限由代码保证为全量，不能在此增减。若需要限制某人的权限，请为其分配其他角色。"
          />
        </template>
      </div>
      <template #footer>
        <el-button v-if="currentUser?.editable" @click="clearOverrides">恢复为角色默认</el-button>
        <el-button @click="userDialog = false">取消</el-button>
        <el-button
          v-if="currentUser?.editable"
          type="primary"
          :loading="savingUser"
          :disabled="!userDirty"
          @click="saveUser"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin: 4px 0 12px; flex-wrap: wrap; }
.toolbar-right { display: flex; align-items: center; gap: 10px; }
.hint { font-size: 12.5px; color: var(--el-text-color-secondary); }
.search { display: flex; gap: 8px; }
.perm-table { border-radius: 10px; }
.perm-name { font-size: 13px; font-weight: 600; }
.code { font-family: 'JetBrains Mono', Consolas, monospace; font-size: 11.5px; color: var(--el-text-color-secondary); }
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
.group { margin-bottom: 18px; }
.group-title { margin: 6px 0 8px; font-size: 14px; font-weight: 600; }

/* ---------- 角色权限：左角色列表 + 右权限面板 ---------- */
/* 原来的「权限 × 角色」矩阵，角色一多列就横向溢出，权限名还被挤出视野；
   改成一次只看一个角色，角色列表再多也只是左栏变长 */
.role-workbench { display: grid; grid-template-columns: 212px minmax(0, 1fr); gap: 16px; align-items: start; }

.role-rail { position: sticky; top: 8px; border: 1px solid var(--line); border-radius: var(--r-md); background: var(--surface); overflow: hidden; }
.rail-head { display: flex; align-items: center; justify-content: space-between; padding: 10px 12px; border-bottom: 1px solid var(--line); font-size: 12px; color: var(--ink-3); letter-spacing: 0.06em; }
.rail-count { font-family: var(--font-mono); }
.rail-list { max-height: 60vh; overflow-y: auto; padding: 6px; }

.role-item { width: 100%; display: flex; align-items: center; gap: 8px; padding: 8px 9px; border: none; border-radius: 8px; background: transparent; font: inherit; text-align: left; cursor: pointer; transition: background 0.15s ease; }
.role-item:hover { background: var(--paper-2); }
.role-item.is-active { background: var(--brand-soft); }
.role-item-main { display: flex; flex-direction: column; min-width: 0; }
.role-item-label { font-size: 13px; line-height: 1.4; color: var(--ink); }
.role-item.is-active .role-item-label { color: var(--brand-deep); font-weight: 600; }
.role-item-code { font-family: var(--font-mono); font-size: 10.5px; color: #a3aca6; letter-spacing: 0.02em; }
.role-item-meta { margin-left: auto; display: flex; align-items: center; gap: 6px; }
.role-item-count { font-family: var(--font-mono); font-size: 11px; color: var(--ink-3); }
.role-item-count i { font-style: normal; color: #c6cbc7; }
.dirty-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--warn); }

.role-panel { border: 1px solid var(--line); border-radius: var(--r-md); background: var(--surface); }
.panel-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 14px; padding: 14px 18px 12px; border-bottom: 1px solid var(--line); }
.panel-title { font-size: 17px; }
.panel-sub { margin-top: 4px; display: flex; flex-wrap: wrap; align-items: center; gap: 6px; font-size: 12px; color: var(--ink-3); }
.panel-accounts { margin-left: 2px; padding-left: 8px; border-left: 1px solid var(--line); }
.panel-actions { display: flex; align-items: center; gap: 8px; }
.panel-tip { margin: 12px 18px 0; padding: 8px 12px; border-radius: 8px; background: var(--paper-2); font-size: 12.5px; color: var(--ink-3); }
.panel-body { padding: 4px 10px 14px; }

.perm-group { margin-top: 10px; }
.perm-group-head { display: flex; align-items: center; gap: 8px; padding: 6px 8px 4px; }
.perm-group-name { font-size: 12px; font-weight: 600; color: var(--ink-2); letter-spacing: 0.04em; }
.perm-group-count { font-family: var(--font-mono); font-size: 11px; color: #b6beb8; }
.perm-group-ops { margin-left: auto; display: flex; gap: 10px; opacity: 0; transition: opacity 0.15s ease; }
.perm-group:hover .perm-group-ops { opacity: 1; }
.mini-btn { padding: 0; border: none; background: none; font: inherit; font-size: 11.5px; color: var(--ink-3); cursor: pointer; }
.mini-btn:hover { color: var(--brand); }

.perm-rows { display: grid; gap: 1px; }
.perm-row { display: flex; align-items: center; gap: 10px; padding: 6px 8px; border-radius: 8px; cursor: pointer; transition: background 0.14s ease; }
.perm-row:hover { background: var(--paper-2); }
.perm-row.is-readonly { cursor: default; }
.perm-row.is-readonly:hover { background: transparent; }
.perm-row :deep(.el-checkbox) { height: auto; margin-right: 0; }
.perm-row-text { display: flex; flex-direction: column; gap: 1px; min-width: 0; }
.perm-row-name { font-size: 13px; line-height: 1.5; color: var(--ink-2); }
.perm-row.is-on .perm-row-name { color: var(--ink); }
.perm-row-desc { font-size: 11.5px; line-height: 1.5; color: var(--ink-3); }
.perm-row-code { margin-left: auto; font-family: var(--font-mono); font-size: 10.5px; color: #c6cbc7; white-space: nowrap; }

@media (max-width: 900px) {
  .role-workbench { grid-template-columns: 1fr; }
  .role-rail { position: static; }
  .rail-list { display: flex; gap: 4px; max-height: none; overflow-x: auto; }
  .role-item { width: auto; flex: none; }
  .perm-row-code { display: none; }
}
.user-head { display: flex; align-items: center; gap: 8px; }
.mono { font-family: 'JetBrains Mono', Consolas, monospace; }
.big { font-size: 15px; font-weight: 600; }
.perm-list { max-height: 46vh; overflow-y: auto; padding-right: 4px; }
.group-block { margin-bottom: 14px; }
.group-label { font-size: 12.5px; font-weight: 600; color: var(--el-text-color-regular); margin-bottom: 6px; }
.checks { display: grid; grid-template-columns: 1fr 1fr; gap: 4px 16px; }
.check-item { display: flex; align-items: center; gap: 6px; }
.check-label { font-size: 13px; }
.state-tag { transform: scale(0.92); }
</style>
