import request from '../utils/request'

/** 全量重建知识图谱 */
export function rebuildGraph() {
  return request.post('/graph/rebuild')
}

/** 图谱现状：实体/关系按类型计数 */
export function getGraphStats() {
  return request.get('/graph/stats')
}

/** 调试查询：看一个问句命中了哪些实体与关系 */
export function queryGraph(question) {
  return request.post('/graph/query', { question })
}
