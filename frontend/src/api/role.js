import request from '../utils/request'

/* ---------------- 角色目录（权限配置页 / 用户管理页共用） ---------------- */

/** 角色列表：[{ name, label, builtin, description, userCount, permissionCount }] */
export function listRoles() {
  return request.get('/admin/roles')
}

/** 新建角色。copyFrom 可选：从已有角色复制权限 */
export function createRole(data) {
  return request.post('/admin/roles', data)
}

/** 改中文名/描述（角色名不可改） */
export function updateRole(name, data) {
  return request.put(`/admin/roles/${name}`, data)
}

/** 删除角色：内置角色、还有账号在用的角色都不能删（后端会给出原因） */
export function deleteRole(name) {
  return request.delete(`/admin/roles/${name}`)
}
