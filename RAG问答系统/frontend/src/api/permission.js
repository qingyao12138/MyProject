import request from '../utils/request'

/* ---------------- 权限配置（仅超级管理员） ---------------- */

/** 权限点目录（含模块中文名，前端分组直接用） */
export function listPermissions() {
  return request.get('/admin/permissions')
}

/** 角色权限矩阵：[{ role, roleLabel, permissions, editable }] */
export function getRolePermissions() {
  return request.get('/admin/permissions/roles')
}

/** 整组替换某角色的权限 */
export function updateRolePermissions(role, permissions) {
  return request.put(`/admin/permissions/roles/${role}`, { permissions })
}

/** 恢复该角色的默认预设 */
export function resetRolePermissions(role) {
  return request.post(`/admin/permissions/roles/${role}/reset`)
}

/** 账号权限详情（角色继承 / 授予 / 收回 / 生效） */
export function getUserPermissions(userId) {
  return request.get(`/admin/permissions/users/${userId}`)
}

/** 整组替换账号的例外项 */
export function updateUserPermissions(userId, granted, revoked) {
  return request.put(`/admin/permissions/users/${userId}`, { granted, revoked })
}
