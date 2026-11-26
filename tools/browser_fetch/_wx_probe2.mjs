import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const UA_WX = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 NetType/WIFI MicroMessenger/7.0.20.1781(0x6700143B) WindowsWechat(0x63090a13) UnifiedPCWindowsWechat(0xf2542035)';
const sleep = ms => new Promise(r => setTimeout(r, ms));

const targets = [
  ['profile_ext', 'https://mp.weixin.qq.com/mp/profile_ext?action=home&__biz=MzU3Mzk2MjgwNw==&scene=124#wechat_redirect'],
  ['article_s', 'https://mp.weixin.qq.com/s/MOVjzhozXtKI2D9hPO0Pkw'],
  ['homepage', 'https://mp.weixin.qq.com/mp/homepage?__biz=MzU3Mzk2MjgwNw==&hid=1&sn=1'],
];

const ctx = await chromium.launchPersistentContext(path.join(HERE, 'edge_profile'), {
  executablePath: EDGE, headless: false, ignoreHTTPSErrors: true,
  viewport: { width: 1440, height: 900 }, locale: 'zh-CN', timezoneId: 'Asia/Shanghai', userAgent: UA_WX,
  args: ['--disable-blink-features=AutomationControlled'],
});
const page = ctx.pages()[0] || await ctx.newPage();

for (const [name, url] of targets) {
  try {
    const resp = await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 45000 });
    await sleep(2000);
    const info = await page.evaluate(() => {
      const t = document.body ? document.body.innerText.replace(/\n{2,}/g, '\n') : '';
      return { title: document.title, len: t.length, head: t.slice(0, 600), finalUrl: location.href };
    });
    console.log('=' .repeat(60));
    console.log(name, 'status', resp && resp.status());
    console.log('TITLE:', info.title, 'TEXTLEN:', info.len);
    console.log('FINAL:', info.finalUrl.slice(0, 200));
    console.log('HEAD:\n' + info.head);
    fs.writeFileSync(path.join(HERE, `_probe_${name}.html`), await page.content(), 'utf8');
  } catch (e) {
    console.log(name, 'ERR', e.message);
  }
  await sleep(1200);
}
await ctx.close();
