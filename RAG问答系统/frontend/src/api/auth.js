import request from '../utils/request'

export function login(data) {
  return request.post('/auth/login', data)
}

export function register(data) {
  return request.post('/auth/register', data)
}

/** 服务端登出：令牌版本 +1，旧 token 立即失效（不是只删 localStorage） */
export function logout() {
  return request.post('/auth/logout')
}