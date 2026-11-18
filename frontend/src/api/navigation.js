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