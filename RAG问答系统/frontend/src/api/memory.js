import request from '../utils/request'

/** 列出当前用户的全部长期记忆 */
export function listMemories() {
  return request.get('/memory/list')
}

/** 手动记一条 */
export function addMemory(content, kind = 'fact') {
  return request.post('/memory/add', { content, kind })
}

/** 删除一条 */
export function deleteMemory(id) {
  return request.delete(`/memory/${id}`)
}

/** 清空全部 */
export function clearMemories() {
  return request.delete('/memory/clear')
}
