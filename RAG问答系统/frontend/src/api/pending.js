import request from '../utils/request'

/** 学生提交拒答问题（chosenDepartmentId 为空 = 交给公共池） */
export function submitPendingQuestion(data) {
  return request.post('/pending-questions', data)
}

/** 列表：范围由后端按角色决定（ADMIN 全部 / DEPT_ADMIN 本部门+公共池 / 学生只看自己） */
export function getPendingQuestions(params) {
  return request.get('/pending-questions', { params })
}

/** 回答（回答会直接切块向量化入知识库，返回 documentId） */
export function answerPendingQuestion(id, answer) {
  return request.put(`/pending-questions/${id}/answer`, { answer })
}

export function closePendingQuestion(id) {
  return request.put(`/pending-questions/${id}/close`)
}
