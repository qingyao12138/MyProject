import request from '../utils/request'

export function getDepartments() {
  return request.get('/departments')
}

export function createDepartment(data) {
  return request.post('/departments', data)
}

export function updateDepartment(id, data) {
  return request.put(`/departments/${id}`, data)
}

export function deleteDepartment(id) {
  return request.delete(`/departments/${id}`)
}

/** 为部门创建管理员账号（一部门一个，密码规则与注册一致） */
export function createDepartmentAdmin(id, data) {
  return request.post(`/departments/${id}/admin`, data)
}

/** 本部门已绑定的账号（不限角色） */
export function getDepartmentAccounts(id) {
  return request.get(`/departments/${id}/accounts`)
}

/** 可绑定到本部门的候选账号（keyword 按账号名搜） */
export function getDepartmentCandidates(id, keyword) {
  return request.get(`/departments/${id}/accounts/candidates`, { params: { keyword } })
}

/** 把已有账号加入本部门（原属其他部门时为转移） */
export function bindDepartmentAccount(id, userId) {
  return request.put(`/departments/${id}/accounts/${userId}`)
}

/** 把账号移出本部门 */
export function unbindDepartmentAccount(id, userId) {
  return request.delete(`/departments/${id}/accounts/${userId}`)
}
