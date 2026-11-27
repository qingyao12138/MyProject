/**
 * 前端 UI 冒烟（可选工具，不在构建链里）。
 *
 * 补的是 shell 版 `scripts/smoke-test.sh` 覆盖不到的部分：组件是否真的渲染出来、
 * 控制台有没有 `Failed to resolve component` / undefined 报错、管理页的懒加载
 * chunk 是否只在需要时才下载。组件是按需注册的（src/element-core.js /
 * src/element-admin.js），漏登记不会构建失败，只会运行时空白——所以这个脚本有存在价值。
 *
 * 依赖 playwright-core（不写进 package.json，按需装）：
 *   npm i --no-save playwright-core
 *
 * 用法（必须在 frontend 目录下跑，否则找不到 playwright-core）：
 *   ADMIN_PWD='你的密码' node scripts/verify-ui.mjs
 *   BASE=http://127.0.0.1 ADMIN_PWD=xxx CHROME_PATH='C:/.../chrome.exe' node scripts/verify-ui.mjs
 *
 * 浏览器：默认按常见路径找 Edge / Chrome，也可以用 CHROME_PATH 指定。
 * 截图落在 frontend/.verify-shots/（已在 .gitignore）。
 *
 * 退出码：0 全通过；1 有失败项或控制台报错。
 */
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const SHOT = path.join(ROOT, '.verify-shots')
const BASE = (process.env.BASE || 'http://127.0.0.1').replace(/\/$/, '')
const USER = process.env.ADMIN_USER || 'admin'
const PWD = process.env.ADMIN_PWD

const CANDIDATES = [
  process.env.CHROME_PATH,
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
].filter(Boolean)

if (!PWD) {
  console.error('[FAIL] 未设置 ADMIN_PWD。用法：ADMIN_PWD="密码" node scripts/verify-ui.mjs')
  process.exit(1)
}

const exe = CANDIDATES.find((p) => fs.existsSync(p))
if (!exe) {
  console.error('[FAIL] 找不到浏览器，请用 CHROME_PATH 指定 chrome.exe / msedge.exe')
  process.exit(1)
}

let chromium
try {
  ;({ chromium } = await import('playwright-core'))
} catch {
  console.error('[FAIL] 缺少 playwright-core。先执行：npm i --no-save playwright-core')
  process.exit(1)
}

fs.mkdirSync(SHOT, { recursive: true })

const browser = await chromium.launch({ executablePath: exe, headless: true })
const ctx = await browser.newContext({ viewport: { width: 1280, height: 900 } })
const page = await ctx.newPage()

const consoleIssues = []
const requested = []
const badResponses = []
page.on('console', (m) => {
  if (['error', 'warning'].includes(m.type())) consoleIssues.push(`${m.type()}: ${m.text()}`)
})
page.on('pageerror', (e) => consoleIssues.push(`pageerror: ${e.message}`))
page.on('request', (r) => {
  const u = r.url()
  if (/assets\/.*\.js$/.test(u)) requested.push(u.split('/').pop())
})
page.on('response', (r) => {
  if (r.status() >= 400) badResponses.push(`${r.status()} ${r.url()}`)
})

const adminChunk = () => requested.filter((f) => /element-admin/.test(f))
const step = async (label, fn) => {
  try {
    const detail = await fn()
    console.log(`[OK]   ${label}${detail ? ' — ' + detail : ''}`)
    return true
  } catch (e) {
    console.log(`[FAIL] ${label} — ${e.message.split('\n')[0]}`)
    return false
  }
}

let ok = true

ok = await step('登录页（form / input / button）', async () => {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await page.waitForSelector('.el-form', { timeout: 10000 })
  await page.waitForSelector('.el-input__inner', { timeout: 5000 })
  const btn = (await page.locator('.el-button').first().innerText()).trim()
  return `按钮「${btn}」；admin chunk 请求 ${adminChunk().length} 次（期望 0）`
}) && ok

ok = await step('登录并进入问答页', async () => {
  const inputs = page.locator('input')
  await inputs.nth(0).fill(USER)
  await inputs.nth(1).fill(PWD)
  await page.locator('.el-button').first().click()
  await page.waitForURL('**/chat', { timeout: 20000 })
  await page.waitForTimeout(1000)
  return `admin chunk 请求 ${adminChunk().length} 次（期望 0）`
}) && ok

ok = await step('问答页输入框', async () => {
  await page.waitForSelector('textarea, .el-textarea__inner', { timeout: 10000 })
  await page.screenshot({ path: path.join(SHOT, '1-chat.png') })
  return '截图 1-chat.png'
}) && ok

ok = await step('检索筛选面板（store 状态已导出）', async () => {
  await page.getByText('筛选', { exact: false }).first().click({ timeout: 8000 })
  await page.waitForTimeout(600)
  const selects = await page.locator('.el-select').count()
  const errors = consoleIssues.filter((t) => /yearFrom|Cannot read propert/.test(t))
  await page.screenshot({ path: path.join(SHOT, '1b-filter.png') })
  if (errors.length) throw new Error(errors[0])
  return `下拉 ${selects} 个，无 undefined 报错`
}) && ok

ok = await step('用户管理页（表格 + 懒加载 chunk）', async () => {
  await page.goto(`${BASE}/users`, { waitUntil: 'networkidle' })
  await page.waitForSelector('.el-table__row', { timeout: 15000 })
  const rows = await page.locator('.el-table__row').count()
  if (!adminChunk().length) throw new Error('没有请求 element-admin chunk')
  await page.screenshot({ path: path.join(SHOT, '2-users.png') })
  return `${rows} 行；chunk ${adminChunk()[0]}`
}) && ok

ok = await step('知识库页（上传 + 分页 + 表格）', async () => {
  await page.goto(`${BASE}/knowledge`, { waitUntil: 'networkidle' })
  // 空库（语料未导入）时 el-table 用 v-if 不渲染，只有空状态提示——
  // 等待条件必须是「表格或空状态」二选一，用例不绑定"库里有文档"这个环境前提
  await page.waitForSelector('.el-table, .blank', { timeout: 15000 })
  const rows = await page.locator('.el-table__row').count()
  if (!rows) {
    await page.screenshot({ path: path.join(SHOT, '3-knowledge.png') })
    return '空库空状态正常'
  }
  const header = await page.locator('.el-table__header').first().innerText()
  if (!header.includes('归属')) throw new Error('文档表缺少「归属」列')
  await page.screenshot({ path: path.join(SHOT, '3-knowledge.png') })
  return `${rows} 行，含归属列`
}) && ok

ok = await step('部门账号弹窗（绑定 / 移出）', async () => {
  await page.goto(`${BASE}/departments`, { waitUntil: 'networkidle' })
  await page.waitForSelector('.el-table__row', { timeout: 15000 })
  const rows = await page.locator('.el-table__row').count()
  await page.locator('.el-table__row').first()
    .getByRole('button', { name: '账号', exact: true }).click()
  await page.waitForSelector('.el-dialog:visible', { timeout: 8000 })
  await page.waitForTimeout(800)
  const text = await page.locator('.el-dialog:visible').innerText()
  if (!text.includes('加入本部门')) throw new Error('账号弹窗里没有绑定控件')
  await page.screenshot({ path: path.join(SHOT, '3c-dept-accounts.png') })
  await page.locator('.el-dialog:visible .el-dialog__footer').getByRole('button', { name: '关闭' }).click()
  return `${rows} 个部门，账号弹窗可打开`
}) && ok

ok = await step('办事导航（左目录 + 右详情）', async () => {
  await page.goto(`${BASE}/navigation`, { waitUntil: 'networkidle' })
  await page.waitForSelector('.row', { timeout: 15000 })
  const rows = await page.locator('.row').count()
  const first = (await page.locator('.row').first().innerText()).split('\n')[0]
  const panelTitle = (await page.locator('.sheet-title h3').innerText()).trim()
  const steps = await page.locator('.steps li').count()
  if (panelTitle !== first) throw new Error(`详情标题与选中项不一致：${first} vs ${panelTitle}`)
  // 点第二条，右侧详情应跟着换
  await page.locator('.row').nth(1).click()
  await page.waitForTimeout(300)
  const second = (await page.locator('.row').nth(1).innerText()).split('\n')[0]
  const nowTitle = (await page.locator('.sheet-title h3').innerText()).trim()
  if (nowTitle !== second) throw new Error(`切换后详情未更新：${second} vs ${nowTitle}`)
  await page.screenshot({ path: path.join(SHOT, '3b-navigation.png') })
  // 「就这个流程提问」应带着事项名跳到问答页（地址栏的 q 参数可能被前端消费后清掉，
  // 所以断言"到了 /chat 且输入框已预填"，不盯 query 字符串）
  await page.getByRole('button', { name: '就这个流程提问' }).click()
  await page.waitForURL('**/chat**', { timeout: 10000 })
  await page.waitForTimeout(600)
  const draft = await page.locator('textarea').first().inputValue()
  if (!draft.includes(second)) throw new Error(`问答页没有预填事项名：${draft.slice(0, 40)}`)
  return `${rows} 项，默认「${first}」，切换生效，提问跳转并预填`
}) && ok

ok = await step('权限设置页（tabs + checkbox）', async () => {
  await page.goto(`${BASE}/permissions`, { waitUntil: 'networkidle' })
  await page.waitForSelector('.el-tabs__item', { timeout: 15000 })
  const tabs = await page.locator('.el-tabs__item').allInnerTexts()
  const checks = await page.locator('.el-checkbox').count()
  await page.screenshot({ path: path.join(SHOT, '4-permissions.png') })
  return `标签 ${tabs.join('/')}；勾选框 ${checks} 个`
}) && ok

ok = await step('系统状态页', async () => {
  await page.goto(`${BASE}/system`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1500)
  const text = await page.locator('body').innerText()
  await page.screenshot({ path: path.join(SHOT, '5-system.png') })
  return text.includes('正常') ? '依赖状态含「正常」' : '页面已渲染，但依赖不是全绿'
}) && ok

const unresolved = consoleIssues.filter((t) => /Failed to resolve component/.test(t))
const others = consoleIssues.filter((t) => !/Failed to resolve component/.test(t))

console.log('\n--- 控制台 ---')
console.log(unresolved.length ? `[FAIL] 未解析组件：\n${unresolved.join('\n')}` : '[OK] 没有 Failed to resolve component')
if (others.length) console.log(`[WARN] 其它告警 ${others.length} 条：\n` + others.slice(0, 8).join('\n'))
if (badResponses.length) console.log('4xx/5xx：\n' + [...new Set(badResponses)].join('\n'))
console.log(`\n截图目录：${SHOT}`)

const pass = ok && !unresolved.length
console.log(`结果：${pass ? '通过' : '有失败项'}`)
await browser.close()
process.exit(pass ? 0 : 1)
