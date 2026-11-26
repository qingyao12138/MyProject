import { chromium } from 'playwright-core';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const sleep = ms => new Promise(r => setTimeout(r, ms));

const ctx = await chromium.launchPersistentContext(path.join(HERE, 'edge_profile'), {
  executablePath: EDGE, headless: true, ignoreHTTPSErrors: true,
  viewport: { width: 1366, height: 900 }, locale: 'zh-CN', timezoneId: 'Asia/Shanghai', userAgent: UA,
  args: ['--disable-blink-features=AutomationControlled'],
});
await ctx.addInitScript(() => {
  Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
});
const page = ctx.pages()[0] || await ctx.newPage();

await page.goto('https://weixin.sogou.com/', { waitUntil: 'domcontentloaded', timeout: 30000 }).catch(e => console.log('home ERR', e.message));
await sleep(2500);
console.log('home len', (await page.content()).length);
console.log('cookies', (await ctx.cookies()).map(c => `${c.name}=${c.value.slice(0, 12)}`).join(', ').slice(0, 400));

const target = 'https://weixin.sogou.com/weixin?type=1&query=' + encodeURIComponent('咸阳师范学院') + '&ie=utf8';
await page.goto(target, { waitUntil: 'domcontentloaded', timeout: 30000 }).catch(e => console.log('q ERR', e.message));
await sleep(3000);
const html = await page.content();
console.log('query len', html.length, 'title', await page.title());
console.log('body:', (await page.evaluate(() => document.body.innerText)).slice(0, 800));
await ctx.close();
