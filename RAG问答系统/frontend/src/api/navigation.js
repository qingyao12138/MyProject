import request from '../utils/request'

export function getNavigationList(keyword) {
  return request.get('/navigation/list', { params: { keyword } })
}

export function getNavigationDetail(id) {
  return request.get(`/navigation/${id}`)
}

export function addNavigation(data) {
  return request.post('/navigation/add', data)
}

export function updateNavigation(data) {
  return request.put('/navigation/update', data)
}

export function deleteNavigation(id) {
  return request.delete(`/navigation/delete/${id}`)
}

// ---- 高频问答沉淀的候选卡片（扫描 / 审核 / 上架） ----
export function scanNavCandidates() {
  return request.post('/nav-candidates/scan')
}

export function getNavCandidates(status) {
  return request.get('/nav-candidates/list', { params: { status } })
}

export function countNavCandidates() {
  return request.get('/nav-candidates/count')
}

export function updateNavCandidate(id, data) {
  return request.put(`/nav-candidates/${id}`, data)
}

export function approveNavCandidate(id, data) {
  return request.put(`/nav-candidates/${id}/approve`, data)
}

export function rejectNavCandidate(id) {
  return request.put(`/nav-candidates/${id}/reject`)
}