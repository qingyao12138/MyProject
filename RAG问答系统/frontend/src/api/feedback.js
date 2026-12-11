import request from '../utils/request'

export function submitFeedback(data) {
  return request.post('/feedback/submit', data)
}

export function getFeedbackList(status) {
  return request.get('/feedback/list', { params: { status } })
}

export function handleFeedback(id, status) {
  return request.put(`/feedback/handle/${id}`, null, { params: { status } })
}

/** 提交一条答案评价（好评 / 差评）。同一条回答重复提交会覆盖，不会产生多条记录 */
export function submitAnswerFeedback(data) {
  return request.post('/feedback/answer', data)
}

/** 批量查「我对这些回答的评价」，用于切换会话后恢复按钮选中态 */
export function getMyAnswerFeedback(historyIds) {
  return request.get('/feedback/answer/mine', {
    params: { historyIds: historyIds.join(',') }
  })
}

/** 看板汇总（管理员） */
export function getAnswerFeedbackStats() {
  return request.get('/feedback/answer/stats')
}

/** 知识库缺口清单（管理员） */
export function getAnswerFeedbackGaps() {
  return request.get('/feedback/answer/gaps')
}

/**
 * 把一个知识缺口转成待解答单（进入部门答疑流转）。
 * 返回 true=新建成功，false=同类问题已在流转中。
 */
export function promoteGap(question, departmentId = null) {
  return request.post('/feedback/answer/gaps/promote', { question, departmentId })
}

/** 最近评价明细（管理员） */
export function getAnswerFeedbackRecent(rating = -1, limit = 50) {
  return request.get('/feedback/answer/recent', { params: { rating, limit } })
}