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
