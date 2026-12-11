import request from '../utils/request'

/**
 * 分页查询操作日志（仅管理员）
 * @param {{page?:number,size?:number,module?:string,username?:string,result?:number,start?:string,end?:string}} params
 */
export function getOperationLogs(params) {
  return request.get('/operation-logs', { params })
}
