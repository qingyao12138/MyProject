import request from '../utils/request'

export function getUserInfo() {
  return request.get('/user/info')
}

/** 修改密码：旧密码校验 + 新密码强度都在后端做，前端只负责收集 */
export function changePassword(oldPassword, newPassword) {
  return request.post('/user/password', { oldPassword, newPassword })
}

/* ---------------- 用户管理（仅超管） ---------------- */

export function listUsers(params) {
  return request.get('/admin/users', { params })
}

export function createUser(data) {
  return request.post('/admin/users', data)
}

/** status: 1 启用 / 0 禁用 */
export function setUserStatus(id, status) {
  return request.put(`/admin/users/${id}/status`, null, { params: { status } })
}

/** 返回一次性临时密码 */
export function resetUserPassword(id) {
  return request.put(`/admin/users/${id}/reset-password`)
}

/** 改角色与部门：data = { role, departmentId } */
export function updateUserRole(id, data) {
  return request.put(`/admin/users/${id}/role`, data)
}
