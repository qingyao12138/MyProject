/**
 * 压测辅助：批量签发 JWT（绕过登录接口的 5 次/分钟 IP 限流）。
 * 用法：node tools/perf/mint_tokens.js <userId> <username> <role> [count]
 * 输出：每行一个 token
 */
const crypto = require('crypto')

const secret = process.env.JWT_SECRET || 'cb319c7e8475474c11991e5873daa6fab5e36a075eca168a4a3ffec7b1ba0ee7'
const b64u = (b) => Buffer.from(b).toString('base64url')

function mint(userId, username, role = 'STUDENT') {
  const now = Math.floor(Date.now() / 1000)
  const payload = {
    jti: 'perf-' + userId + '-' + now,
    iss: 'student-rag',
    sub: username,
    userId,
    role,
    ver: 0,
    iat: now,
    exp: now + 8 * 3600
  }
  const h = b64u(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
  const p = b64u(JSON.stringify(payload))
  const sig = crypto.createHmac('sha256', secret).update(h + '.' + p).digest('base64url')
  return h + '.' + p + '.' + sig
}

const [userId, username, role, count] = process.argv.slice(2)
if (!userId || !username) {
  console.error('usage: node mint_tokens.js <userId> <username> <role>')
  process.exit(1)
}
if (count) {
  const base = Number(userId)
  for (let i = 0; i < Number(count); i++) {
    console.log(mint(base + i, username + (i + 1), role || 'STUDENT'))
  }
} else {
  console.log(mint(Number(userId), username, role || 'STUDENT'))
}
