import { chromium } from 'playwright-core';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const sleep = ms => new Promise(r => setTimeout(r, ms));

const biz = 'MzAxNDYzMjE0Mg==';
const urls = [
  ['homepage1', `https://mp.weixin.qq.com/mp/homepage?__biz=${biz}&hid=1&sn=0&scene=18`],
  ['homepage2', `https://mp.weixin.qq.com/mp/homepage?__biz=${biz}&hid=2&sn=0&scene=18`],
];

const ctx = await chromium.launchPersistentContext(path.join(HERE, 'edge_profile'), {
  executablePath: EDGE, headless: true, ignoreHTTPSErrors: true,
  viewport: { width: 1280, height: 900 }, locale: 'zh-CN', timezoneId: 'Asia/Shanghai', userAgent: UA,
  args: ['--disable-blink-features=AutomationControlled'],
});
await ctx.addInitScript(() => {
  Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
});
const page = ctx.pages()[0] || await ctx.newPage();
page.on('response', async r => {
  const u = r.url();
  if (/mp\.weixin\.qq\.com\/mp\/(getalbum|homepage|profile_ext|appmsg)/.test(u) && !u.includes('/mp/homepage?__biz')) {
    console.log('XHR', r.status(), u.slice(0, 180));
  }
});

for (const [name, url] of urls) {
  try {
    const resp = await page.goto(url, { waitUntil: 'networkidle', timeout: 45000 });
    await sleep(2500);
    const info = await page.evaluate(() => {
      const links = [...document.querySelectorAll('a')].map(a => ({ t: (a.innerText || '').trim().replace(/\s+/g, ' ').slice(0, 60), h: a.href })).filter(x => x.t);
      return { title: document.title, text: document.body.innerText.replace(/\n{2,}/g, '\n').slice(0, 1200), links: links.slice(0, 40) };
    });
    console.log('='.repeat(60));
    console.log(name, resp && resp.status(), 'TITLE:', info.title);
    console.log('TEXT:', info.text.slice(0, 500).replace(/\n/g, ' | '));
    info.links.forEach(l => console.log('  ', l.t, '->', l.h.slice(0, 110)));
  } catch (e) {
    console.log(name, 'ERR', e.message);
  }
}
await ctx.close();
