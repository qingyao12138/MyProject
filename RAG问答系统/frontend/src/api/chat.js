import request from '../utils/request'
import { API_BASE } from '../utils/apiBase'

export function askQuestion(question, sessionId) {
  return request.post('/chat/ask', { question, sessionId })
}

export function getChatHistory(page = 1, size = 20, keyword = '') {
  // keyword 为空时不带这个参数：后端按"没传"处理，和以前的行为完全一致
  const params = { page, size }
  if (keyword && keyword.trim()) {
    params.keyword = keyword.trim()
  }
  return request.get('/chat/history', { params })
}

/** 依据原文：历史记录只有文档名，按名字反查正文 */
export function getSourceContent(filename) {
  return request.post('/chat/source-content', { filename })
}

/** 取某个会话的全部轮次 */
export function getSession(sessionId) {
  return request.get(`/chat/session/${sessionId}`)
}

/** 重命名会话（标题写在该会话的每一轮记录上） */
export function renameSession(sessionId, title) {
  return request.put(`/chat/session/${sessionId}/title`, { title })
}

/** 删除会话及其全部轮次（评价记录随外键级联删除） */
export function deleteSession(sessionId) {
  return request.delete(`/chat/session/${sessionId}`)
}

/**
 * 批量删除会话（每条勾选记录代表一个会话）。
 * 用 POST 而不是 DELETE：勾选列表只能放请求体，老代理会丢掉 DELETE 的 body。
 */
export function deleteSessions(sessionIds) {
  return request.post('/chat/sessions/batch-delete', { sessionIds })
}

/**
 * 流式问答（SSE）。
 * 后端事件顺序：meta（来源与会话）→ 可选多个 thinking（本地思考模式的思考增量）→ 多个 delta（增量文本）→ done（落库后的完整结果）
 * thinking 事件只用于进度提示，内容不进答案；不认识它的调用方可以直接忽略。
 * filters: { yearFrom, yearTo, source } 元数据过滤，字段可省略
 * thinkLevel: 'off' | 'low' | 'medium' | 'high'，省略则用服务端配置；只对本地模型有效
 * 返回 AbortController，可用于「停止生成」。
 */
export function askStream({ question, sessionId, filters, thinkLevel, replaceHistoryId, onMeta, onThinking, onDelta, onDone, onError }) {
  const controller = new AbortController()

  const handleFrame = (frame) => {
    let event = 'message'
    const dataLines = []

    frame.split('\n').forEach((line) => {
      if (line.startsWith('event:')) {
        event = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).replace(/^ /, ''))
      }
    })

    if (!dataLines.length) return
    const raw = dataLines.join('\n')

    let payload = raw
    try {
      payload = JSON.parse(raw)
    } catch (e) {
      // 非 JSON 时按纯文本处理
    }

    if (event === 'meta') onMeta?.(payload)
    else if (event === 'thinking') onThinking?.(typeof payload === 'string' ? payload : payload.text || '')
    else if (event === 'delta') onDelta?.(typeof payload === 'string' ? payload : payload.text || '')
    else if (event === 'done') onDone?.(payload)
    else if (event === 'error') onError?.(new Error(payload.message || '生成失败'))
  }

  ;(async () => {
    try {
      const response = await fetch(`${API_BASE}/chat/stream`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${localStorage.getItem('token') || ''}`
        },
        body: JSON.stringify({ question, sessionId, thinkLevel,
          ...(replaceHistoryId ? { replaceHistoryId } : {}),
          ...(filters || {}) }),
        signal: controller.signal
      })

      if (!response.ok) {
        if (response.status === 401) {
          throw new Error('登录已过期，请重新登录')
        }
        throw new Error(`请求失败（${response.status}）`)
      }

      const reader = response.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''

      while (true) {
        const { done, value } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')

        let index
        while ((index = buffer.indexOf('\n\n')) >= 0) {
          const frame = buffer.slice(0, index)
          buffer = buffer.slice(index + 2)
          if (frame.trim()) handleFrame(frame)
        }
      }
    } catch (error) {
      if (error.name === 'AbortError') {
        onError?.(Object.assign(new Error('已停止生成'), { aborted: true }))
        return
      }
      onError?.(error)
    }
  })()

  return controller
}
