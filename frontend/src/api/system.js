import request from '../utils/request'
import { API_BASE } from '../utils/apiBase'

/** 运行时指标（仅管理员）：JVM、接口请求量与耗时、缓存命中率 */
export function getSystemMetrics() {
  return request.get('/system/metrics')
}

/**
 * 依赖健康详情。用原生 fetch 而不是封装的 request：
 * 关键依赖挂掉时接口返回 503，axios 会走错误分支并被拦截器弹「请求失败」，
 * 但这里恰恰需要读出 503 响应体里的 components 才能告诉用户「哪个依赖挂了」。
 *
 * 公开的 /api/health 只返回总体状态（防内网拓扑泄露），详细组件需要
 * system:view 权限，所以这里显式带 Authorization 头。
 */
export async function getHealth() {
  const token = localStorage.getItem('token')
  const response = await fetch(`${API_BASE}/health/details`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
  if (response.status === 401 || response.status === 403) {
    return {}
  }
  const body = await response.json()
  return body?.data || {}
}
