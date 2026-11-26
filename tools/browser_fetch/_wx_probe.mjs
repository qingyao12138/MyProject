import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) '
         + 'Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0';
const sleep = ms => new Promise(r => setTimeout(r, ms));

const url = process.argv[2] || 'https://weixin.sogou.com/weixin?type=1&query=%E5%92%B8%E9%98%B3%E5%B8%88%E8%8C%83%E5%AD%A6%E9%99%A2';

const ctx = await chromium.launchPersistentContext(path.join(HERE, 'edge_profile'), {
  executablePath: EDGE,
  headless: false,
  ignoreHTTPSErrors: true,
  viewport: { width: 1440, height: 900 },
  locale: 'zh-CN',
  timezoneId: 'Asia/Shanghai',
  userAgent: UA,
  args: ['--disable-blink-features=AutomationControlled'],
});
await ctx.addInitScript(() => {
  Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
  Object.defineProperty(navigator, 'languages', { get: () => ['zh-CN', 'zh', 'en'] });
});
const page = ctx.pages()[0] || await ctx.newPage();
page.on('response', async r => {
  const u = r.url();
  if (u.includes('weixin.sogou') || u.includes('mp.weixin')) {
    console.log('RESP', r.status(), u.slice(0, 160));
  }
});
try {
  const resp = await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 45000 });
  console.log('status', resp && resp.status(), 'url', page.url());
  await sleep(2500);
  const info = await page.evaluate(() => {
    const anchors = [...document.querySelectorAll('a')].map(a => ({ t: (a.innerText || '').trim().slice(0, 60), h: a.getAttribute('href') || '' })).filter(x => x.t);
    return { title: document.title, body: document.body.innerText.slice(0, 1500), anchors: anchors.slice(0, 60), html_len: document.documentElement.outerHTML.length };
  });
  console.log('TITLE:', info.title, 'HTML_LEN:', info.html_len);
  console.log('BODY:\n' + info.body);
  console.log('ANCHORS:');
  info.anchors.forEach(a => console.log('  ', a.t, '->', a.h.slice(0, 140)));
  fs.writeFileSync(path.join(HERE, '_sogou_test.html'), await page.content(), 'utf8');
} catch (e) {
  console.log('ERR', e.message);
}
await sleep(500);
await ctx.close();
