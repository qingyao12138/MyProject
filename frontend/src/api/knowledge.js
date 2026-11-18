import request from '../utils/request'

export function uploadDocument(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/knowledge/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function getDocumentList() {
  return request.get('/knowledge/documents')
}

export function reviewDocument(id, status) {
  return request.put(`/knowledge/review/${id}`, null, { params: { status } })
}

export function deleteDocument(id) {
  return request.delete(`/knowledge/delete/${id}`)
}