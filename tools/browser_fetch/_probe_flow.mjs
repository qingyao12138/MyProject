import { chromium } from 'playwright-core'

const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
const browser = await chromium.launch({ executablePath: EDGE, headless: true })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })

const logs = []
page.on('console', (m) => logs.push(`${m.type()}: ${m.text()}`))
page.on('pageerror', (e) => logs.push(`pageerror: ${e.message}`))

await page.goto('http://127.0.0.1/', { waitUntil: 'networkidle' })
await page.evaluate(async () => {
  const res = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'teacher1', password: 'Campus#2026' })
  })
  const data = await res.json()
  localStorage.setItem('token', data.data.token)
  localStorage.setItem('role', 'ADMIN')
  localStorage.setItem('permissions', JSON.stringify(['knowledge:upload']))
})

// 伪装成超管：让 /user/info 返回 ADMIN 与上传权限
await page.route('**/api/user/info', async (route) => {
  route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify({
      code: 200,
      message: 'success',
      data: {
        id: 3,
        username: 'teacher1',
        roleName: 'ADMIN',
        permissions: ['knowledge:upload', 'knowledge:review', 'knowledge:delete']
      }
    })
  })
})

await page.goto('http://127.0.0.1/knowledge', { waitUntil: 'networkidle' })
await page.waitForTimeout(800)

console.log('folder btn =', await page.getByRole('button', { name: '上传文件夹' }).count())

const chooserPromise = page.waitForEvent('filechooser', { timeout: 5000 }).catch(() => null)
await page.getByRole('button', { name: '上传文件夹' }).click()
const chooser = await chooserPromise
console.log('filechooser opened =', !!chooser)

if (chooser) {
  await chooser.setFiles('D:/wb_folder_test')
  await page.waitForTimeout(1200)
  console.log('dialog visible =', await page.locator('.el-dialog').filter({ hasText: '上传文件夹' }).isVisible().catch(() => false))
  console.log('rows =', await page.locator('.batch-name').allInnerTexts())
  console.log('start disabled =', await page.getByRole('button', { name: '开始上传' }).isDisabled().catch(() => 'n/a'))
  await page.screenshot({ path: 'D:/wb_probe_flow.png' })
}

console.log('--- console logs ---')
console.log(logs.slice(-15).join('\n'))
await browser.close()
