import { chromium } from 'playwright-core';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const sleep = ms => new Promise(r => setTimeout(r, ms));

const biz = process.argv[2] || 'MzAxNDYzMjE0Mg==';

const ctx = await chromium.launchPersistentContext(path.join(HERE, 'edge_profile'), {
  executablePath: EDGE, headless: true, ignoreHTTPSErrors: true,
  viewport: { width: 1280, height: 900 }, locale: 'zh-CN', timezoneId: 'Asia/Shanghai', userAgent: UA,
  args: ['--disable-blink-features=AutomationControlled'],
});
const page = ctx.pages()[0] || await ctx.newPage();
page.on('response', async r => {
  const u = r.url();
  if (u.includes('mp.weixin.qq.com')) console.log('RESP', r.status(), u.replace('https://mp.weixin.qq.com', '').slice(0, 190));
});

for (const hid of [2, 3, 4, 5, 6, 7, 8, 9, 10]) {
  const url = `https://mp.weixin.qq.com/mp/homepage?__biz=${biz}&hid=${hid}&sn=0&scene=18`;
  try {
    await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 40000 });
    await sleep(1500);
    const info = await page.evaluate(() => ({
      title: document.title,
      n: [...document.querySelectorAll('a')].filter(a => a.href.includes('/s?__biz')).length,
      txt: document.body.innerText.replace(/\s+/g, ' ').slice(0, 180),
    }));
    console.log(`hid=${hid} title=${info.title} articleLinks=${info.n} :: ${info.txt}`);
  } catch (e) {
    console.log(`hid=${hid} ERR ${e.message.slice(0, 60)}`);
  }
}
await ctx.close();
