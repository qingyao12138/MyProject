import request from '../utils/request'
import { API_BASE } from '../utils/apiBase'

/** 运行时指标（仅管理员）：JVM、接口请求量与耗时、缓存命中率 */
export function getSystemMetrics() {
  return request.get('/system/metrics')
}

/**
 * 依赖健康。用原生 fetch 而不是封装的 request：
 * /api/health 在关键依赖挂掉时返回 503，axios 会走错误分支并被拦截器弹「请求失败」，
 * 但这里恰恰需要读出 503 响应体里的 components 才能告诉用户「哪个依赖挂了」。
 */
export async function getHealth() {
  const response = await fetch(`${API_BASE}/health`)
  const body = await response.json()
  return body?.data || {}
}
