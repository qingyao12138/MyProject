/**
 * 知识图谱多跳评测：固定问题集，检查图谱能否带出预期实体。
 *
 * 不调生成模型，只打 /api/graph/query，因此结果稳定、秒级完成，适合反复回归。
 * 用法：
 *   node tools/graph/eval_multihop.js [userId] [tokenVersion]
 * 读取 Demo/.env 的 JWT_SECRET；后端默认 http://127.0.0.1:8080。
 */
const crypto = require('crypto')
const fs = require('fs')
const path = require('path')

const root = path.resolve(__dirname, '../..')
const envPath = path.join(root, '.env')
if (fs.existsSync(envPath)) {
  for (const line of fs.readFileSync(envPath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z_]+)=(.*)$/)
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2]
  }
}

const secret = process.env.JWT_SECRET
if (!secret) {
  console.error('缺少 JWT_SECRET（在 Demo/.env 或环境变量中设置）')
  process.exit(1)
}

const userId = Number(process.argv[2] || 1)
const ver = Number(process.argv[3] || 1)
const base = process.env.GRAPH_EVAL_BASE || 'http://127.0.0.1:8080'

function mint() {
  const b64u = (x) => Buffer.from(x).toString('base64url')
  const now = Math.floor(Date.now() / 1000)
  const payload = {
    jti: 'graph-eval-' + now,
    iss: 'student-rag',
    sub: 'graph-eval',
    userId,
    role: 'ADMIN',
    ver,
    iat: now,
    exp: now + 3600
  }
  const h = b64u(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
  const p = b64u(JSON.stringify(payload))
  const s = crypto.createHmac('sha256', secret).update(h + '.' + p).digest('base64url')
  return h + '.' + p + '.' + s
}

// 每例：问题 + 上下文里必须出现的实体名；negative 表示预期查不到
const cases = [
  { q: '教务处负责办理哪些事项', expect: ['转专业申请', '开具在读证明'] },
  { q: '后勤管理处负责什么', expect: ['宿舍报修', '后勤保障与安全保卫处'] },
  { q: '学生服务中心能办什么', expect: ['补办校园卡'] },
  { q: '图书馆借书归哪个部门管', expect: ['图书馆'] },
  { q: '申请奖学金找哪个部门', expect: ['学生工作处'] },
  { q: '形势与政策在哪个教室上', expect: ['鲁维颖', '3-109'] },
  { q: '转专业申请由谁承办', expect: ['教务处'] },
  { q: '今天食堂有什么菜', negative: true }
]

async function main() {
  const token = mint()
  let pass = 0
  const detail = []
  for (const c of cases) {
    const res = await fetch(base + '/api/graph/query', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token },
      body: JSON.stringify({ question: c.q })
    })
    if (!res.ok) {
      detail.push({ question: c.q, ok: false, reason: 'HTTP ' + res.status })
      continue
    }
    const body = await res.json()
    const ctx = (body.data && body.data.context) || ''
    let ok
    if (c.negative) {
      ok = !ctx
    } else {
      ok = c.expect.every((name) => ctx.includes(name))
    }
    if (ok) pass++
    detail.push({ question: c.q, ok, expect: c.expect || 'none', context: ctx })
  }

  console.log('问题'.padEnd(30) + '结果')
  for (const d of detail) {
    console.log(String(d.question).padEnd(30) + (d.ok ? 'PASS' : 'FAIL'))
  }
  const rate = ((pass / cases.length) * 100).toFixed(1)
  console.log(`\n通过 ${pass}/${cases.length}，通过率 ${rate}%`)
  const out = path.join(__dirname, 'result_multihop.json')
  fs.writeFileSync(out, JSON.stringify({ at: new Date().toISOString(), pass, total: cases.length, rate, detail }, null, 2))
  console.log('明细写入 ' + out)
  process.exit(pass === cases.length ? 0 : 2)
}

main().catch((e) => {
  console.error(e)
  process.exit(1)
})
