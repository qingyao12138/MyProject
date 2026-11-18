import request from '../utils/request'

export function getUserInfo() {
  return request.get('/user/info')
}

/** 修改密码：旧密码校验 + 新密码强度都在后端做，前端只负责收集 */
export function changePassword(oldPassword, newPassword) {
  return request.post('/user/password', { oldPassword, newPassword })
}
