import request from '../utils/request'

/** 数据库接入：开关状态、本次进度、导出器连通性（仅管理员） */
export function getIntegrationStatus() {
  return request.get('/admin/integration/status')
}

/** 启用 / 停用。停用不会删除已导入的数据 */
export function setIntegrationEnabled(enabled) {
  return request.put('/admin/integration/enabled', { enabled })
}

/**
 * 提交一次接入（异步）。
 * 入参与导出器的 ConnectionSpec 一致：type/host/port/database/username/password/schema，
 * 或给 url 走自定义 JDBC。密码只在本次请求里，不落库。
 */
export function startIntegration(payload) {
  return request.post('/admin/integration/run', payload)
}
