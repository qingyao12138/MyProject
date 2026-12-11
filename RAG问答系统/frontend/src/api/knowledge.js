import request from '../utils/request'

export function uploadDocument(file, { onProgress, autoApprove = false } = {}) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/knowledge/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    // 解析 + 切片 + 向量化是同步做的，大文件可能远超默认 30 秒
    timeout: 10 * 60 * 1000,
    params: autoApprove ? { autoApprove: true } : undefined,
    onUploadProgress: (e) => {
      if (onProgress && e.total) {
        onProgress(Math.round((e.loaded / e.total) * 100))
      }
    }
  })
}

export function getDocumentList(params) {
  return request.get('/knowledge/documents', { params })
}

/** 点开阅读：返回按分块拼回的正文（超长会截断并标记 truncated） */
export function getDocumentContent(id) {
  return request.get(`/knowledge/documents/${id}/content`)
}

// ---- 服务器目录批量导入（异步任务） ----
export function importFromPath(path, autoApprove) {
  return request.post('/knowledge/import/path', { path, autoApprove })
}

/** 列出白名单根目录下的一级子目录，供「选择目录」级联展开 */
export function getImportDirs(path) {
  // 用 POST 传路径：GET 查询参数里的 "/" 会被编码成 %2F，后端会当成白名单外路径
  return request.post('/knowledge/import/dirs', { path: path || null })
}

export function getImportTask(taskId) {
  return request.get(`/knowledge/import/tasks/${taskId}`)
}

export function cancelImportTask(taskId) {
  return request.post(`/knowledge/import/tasks/${taskId}/cancel`)
}

export function reviewDocument(id, status) {
  return request.put(`/knowledge/review/${id}`, null, { params: { status } })
}

export function deleteDocument(id) {
  return request.delete(`/knowledge/delete/${id}`)
}

/** 批量删除：传一组 id，后端逐条处理并返回成功/失败统计 */
export function deleteDocuments(ids) {
  return request.post('/knowledge/delete-batch', { ids })
}

/* ---------- 运维（重建索引 / 重算摘要 / 清缓存 / 检索调试） ---------- */

/**
 * 重建全量分块向量。后端同步跑完才返回，2 万分块实测要几分钟，
 * 所以单独把超时放宽，不能用默认的 30 秒。
 */
export function reindexVectors() {
  return request.post('/knowledge/reindex', null, { timeout: 30 * 60 * 1000 })
}

/** 批量重算文档摘要 */
export function buildSummaries() {
  return request.post('/knowledge/summaries/build', null, { timeout: 10 * 60 * 1000 })
}

/** 清空问答链路的检索缓存（很快） */
export function clearKnowledgeCache() {
  return request.post('/knowledge/cache/clear')
}

/** 检索链路追踪：评测定位"gold 文档死在哪一步"，返回各阶段命中的文档 */
export function traceRetrieval(question) {
  return request.post('/knowledge/trace', { question }, { timeout: 120 * 1000 })
}