/**
 * 端到端压测：逐级加压 /api/chat/stream，测检索 + 重排 + 生成的真实容量。
 *
 * 用法：
 *   node tools/perf/load_test.js --tokens /tmp/perf_tokens.txt --levels 1,2,4,8,16,32 --duration 30
 *
 * 说明：
 * - 每个并发 worker 循环发请求，直到该级时间窗结束；
 * - token 在账号池里轮换，规避单账号 20 次/分钟限流；
 * - 记录 TTFT（首个事件）与总时长，区分成功 / 429 / 其他错误 / 超时；
 * - 结果同时打印表格并写入 tools/perf/result.json。
 */
const fs = require('fs')
const path = require('path')

const args = process.argv.slice(2)
function arg(name, def) {
  const i = args.indexOf('--' + name)
  return i >= 0 ? args[i + 1] : def
}

const tokenFile = arg('tokens', '/tmp/perf_tokens.txt')
const levels = arg('levels', '1,2,4,8,16,32').split(',').map(Number)
const durationMs = Number(arg('duration', '30')) * 1000
const timeoutMs = Number(arg('timeout', '120')) * 1000
const baseUrl = arg('url', 'http://127.0.0.1:8080')
const outFile = arg('out', path.join(__dirname, 'result.json'))
const adminToken = arg('admin', '')

const tokens = fs.readFileSync(tokenFile, 'utf8').split('\n').map(s => s.trim()).filter(Boolean)
if (!tokens.length) { console.error('no tokens'); process.exit(1) }

// 图书馆主题 x 疑问变体，生成足够多的唯一问句，避免命中查询缓存
const topics = [
  '图书馆开放时间', '图书馆闭馆时间', '图书馆借书数量', '图书馆借阅期限',
  '图书馆续借方法', '图书馆预约座位', '图书馆电子资源使用', '图书馆数据库访问',
  '图书馆自习室', '图书馆办证', '图书馆借书证挂失', '图书馆丢书赔偿',
  '图书馆馆藏分布', '图书馆新书推荐', '图书馆讲座活动', '图书馆考研自习',
  '图书馆复印打印', '图书馆存包', '图书馆入馆要求', '图书馆假期开放'
]
const variants = ['是什么', '怎么办', '在哪里', '要多少钱', '什么时候', '需要什么材料', '可以吗', '多长时间', '有什么规定', '怎么查询']
const questions = []
for (const t of topics) for (const v of variants) questions.push(t + v)

function pct(arr, p) {
  if (!arr.length) return null
  const a = [...arr].sort((x, y) => x - y)
  const i = Math.min(a.length - 1, Math.max(0, Math.ceil(a.length * p) - 1))
  return a[i]
}

async function oneRequest(token, question) {
  const t0 = Date.now()
  const ctrl = new AbortController()
  const timer = setTimeout(() => ctrl.abort(), timeoutMs)
  const rec = { ok: false, status: 0, total: 0, ttft: null, chars: 0, error: null, refused: false }
  try {
    const res = await fetch(baseUrl + '/api/chat/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Authorization': 'Bearer ' + token
      },
      body: JSON.stringify({ question }),
      signal: ctrl.signal
    })
    rec.status = res.status
    if (!res.ok) {
      let body = ''
      try { body = (await res.text()).slice(0, 120) } catch (e) {}
      rec.error = body || ('HTTP ' + res.status)
      rec.total = Date.now() - t0
      return rec
    }
    const reader = res.body.getReader()
    const dec = new TextDecoder()
    let buf = ''
    let finished = false
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buf += dec.decode(value, { stream: true })
      let idx
      while ((idx = buf.indexOf('\n\n')) >= 0) {
        const frame = buf.slice(0, idx)
        buf = buf.slice(idx + 2)
        const evLine = frame.split('\n').find(l => l.startsWith('event:'))
        const dataLine = frame.split('\n').find(l => l.startsWith('data:'))
        const ev = evLine ? evLine.slice(6).trim() : ''
        const data = dataLine ? dataLine.slice(5).trim() : ''
        if (rec.ttft == null && ev) rec.ttft = Date.now() - t0
        if (ev === 'delta') {
          rec.chars += data.length
        } else if (ev === 'meta') {
          try { rec.refused = JSON.parse(data).refused === true } catch (e) {}
        } else if (ev === 'done') {
          finished = true
        } else if (ev === 'error') {
          rec.error = data.slice(0, 120)
        }
      }
      if (finished) break
    }
    rec.ok = finished && !rec.error
    rec.total = Date.now() - t0
  } catch (e) {
    rec.total = Date.now() - t0
    rec.error = e.name === 'AbortError' ? 'timeout' : String(e.message || e)
  } finally {
    clearTimeout(timer)
  }
  return rec
}

let tokenIdx = 0
let qIdx = 0

async function clearCache() {
  if (!adminToken) return
  try {
    await fetch(baseUrl + '/api/knowledge/cache/clear', {
      method: 'POST', headers: { 'Authorization': 'Bearer ' + adminToken }
    })
  } catch (e) {}
}

async function runLevel(concurrency) {
  await clearCache()
  const deadline = Date.now() + durationMs
  const results = []

  async function worker() {
    while (Date.now() < deadline) {
      const token = tokens[tokenIdx++ % tokens.length]
      const q = questions[qIdx++ % questions.length]
      const r = await oneRequest(token, q)
      results.push(r)
    }
  }

  const t0 = Date.now()
  await Promise.all(Array.from({ length: concurrency }, worker))
  const elapsed = Date.now() - t0

  const ok = results.filter(r => r.ok)
  const c429 = results.filter(r => r.status === 429).length
  const timeouts = results.filter(r => r.error === 'timeout').length
  const otherErr = results.length - ok.length - c429 - timeouts
  const cacheHit = ok.filter(r => r.total < 800).length
  const totals = ok.map(r => r.total)
  const ttfts = ok.filter(r => r.ttft != null).map(r => r.ttft)

  return {
    concurrency,
    elapsedMs: elapsed,
    requests: results.length,
    ok: ok.length,
    rate429: c429,
    timeouts,
    otherErr,
    qps: +(results.length / (elapsed / 1000)).toFixed(2),
    okQps: +(ok.length / (elapsed / 1000)).toFixed(2),
    successRate: results.length ? +(ok.length / results.length * 100).toFixed(1) : 0,
    total: {
      p50: pct(totals, 0.5), p90: pct(totals, 0.9), p95: pct(totals, 0.95), p99: pct(totals, 0.99),
      max: totals.length ? Math.max(...totals) : null
    },
    ttft: { p50: pct(ttfts, 0.5), p95: pct(ttfts, 0.95) },
    refused: ok.filter(r => r.refused).length,
    cacheHit
  }
}

(async () => {
  console.log(`tokens=${tokens.length} questions=${questions.length} levels=${levels.join(',')} duration=${durationMs / 1000}s`)
  const all = []
  for (const c of levels) {
    process.stdout.write(`- 并发 ${c} 运行中...`)
    const r = await runLevel(c)
    all.push(r)
    console.log(` 完成：${r.ok}/${r.requests} 成功，${r.qps} QPS，p95 ${r.total.p95}ms`)
  }

  const header = ['并发', '请求', '成功', '429', '超时', '其他错误', 'QPS', '成功率', 'p50', 'p95', 'p99', 'TTFT-p95', '疑似缓存', '拒答']
  const rows = all.map(r => [r.concurrency, r.requests, r.ok, r.rate429, r.timeouts, r.otherErr,
    r.qps, r.successRate + '%', r.total.p50 ?? '-', r.total.p95 ?? '-', r.total.p99 ?? '-', r.ttft.p95 ?? '-', r.cacheHit, r.refused])
  const widths = header.map((h, i) => Math.max(String(h).length * 2, ...rows.map(row => String(row[i]).length)))
  const pad = (s, w) => String(s) + ' '.repeat(Math.max(0, w - String(s).length))
  console.log('\n' + header.map((h, i) => pad(h, widths[i])).join('  '))
  console.log(widths.map(w => '-'.repeat(w)).join('  '))
  for (const row of rows) console.log(row.map((v, i) => pad(v, widths[i])).join('  '))

  fs.writeFileSync(outFile, JSON.stringify({ meta: { levels, durationMs, questions: questions.length, tokens: tokens.length, baseUrl }, results: all }, null, 2))
  console.log('\n写入 ' + outFile)
})()
