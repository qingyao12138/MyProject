/** 临时复现：1000px 宽（compact 断点内）侧栏行为。用完即删。 */
import { chromium } from 'playwright-core'
import fs from 'node:fs'

const BASE = 'http://127.0.0.1'
const OUT = 'C:/Users/27443/AppData/Local/Temp/newchat'
fs.mkdirSync(OUT, { recursive: true })
const executablePath =
  process.env.CHROME_PATH ||
  ['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
   'C:/Program Files/Google/Chrome/Application/chrome.exe',
   'C:/Users/27443/AppData/Local/ms-playwright/chromium-1248/chrome-win64/chrome.exe']
    .find((p) => fs.existsSync(p))

const browser = await chromium.launch({ executablePath, headless: true })
const page = await (await browser.newContext({ viewport: { width: 1000, height: 800 } })).newPage()

await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.locator('input').nth(0).fill('zhangsan')
await page.locator('input').nth(1).fill('123456')
await page.locator('.el-button').first().click()
await page.waitForURL('**/chat', { timeout: 30000 })
await page.waitForTimeout(1200)

console.log('shell class:', await page.locator('.shell').getAttribute('class'))
console.log('rail box:', JSON.stringify(await page.locator('aside.rail').boundingBox()))
await page.screenshot({ path: `${OUT}/narrow-before.png` })

// 点汉堡按钮尝试展开
await page.locator('button.icon-btn').first().click()
await page.waitForTimeout(500)
console.log('点汉堡后 shell class:', await page.locator('.shell').getAttribute('class'))
console.log('点汉堡后 rail box:', JSON.stringify(await page.locator('aside.rail').boundingBox()))
await page.screenshot({ path: `${OUT}/narrow-after-toggle.png` })

// 点新对话
await page.locator('button.icon-btn').first().click() // 先收起/再切回
await page.waitForTimeout(300)
await browser.close()
console.log('done')
