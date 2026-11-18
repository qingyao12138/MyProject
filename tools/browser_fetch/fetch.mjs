/**
 * 用真实浏览器（本机 Edge）抓「协议层抓不到」的页面。
 *
 * 为什么单独写一个：crawl_links.py 走 urllib，只能拿到 HTTP 层面的东西，
 * 三类页面它注定失败：
 *   1) robots.txt 明令 Disallow，脚本守规矩主动放弃（moe.gov.cn / baike / snnu）
 *   2) 站点要 JS 渲染，静态 HTML 里没有正文（陕西教育厅访谈页、学院首页）
 *   3) 反爬中间件直接回 412，要先拿 cookie 再放行（阳光高考）
 * 这里用真浏览器 + 拟人化操作（随机鼠标轨迹、分段滚动、随机停留）过这三类，
 * 抓完仍然按 crawl_links.py 的命名规则落 docs/*.txt，import_docs.py 不用改。
 *
 * 用法：
 *   node fetch.mjs                 # 抓 links.jsonl 里所有非 ok 条目
 *   node fetch.mjs --only moe      # 只抓 URL 含 moe 的
 *   node fetch.mjs --headless      # 无头（百度百科会更容易撞验证）
 */
import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

// 项目路径含中文，import.meta.url 是百分号编码的，必须走 fileURLToPath 还原
const HERE = path.dirname(fileURLToPath(import.meta.url));
const OUT = path.join(HERE, '..', '..', 'campus_data', '09_权威链接补抓');
const RAW = path.join(OUT, '_browser_raw');
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) '
         + 'Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0';

const args = process.argv.slice(2);
const arg = k => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : ''; };
const has = k => args.includes(k);
const HEADLESS = has('--headless');
const FORCE = has('--force');
const ONLY = arg('--only');

const sleep = ms => new Promise(r => setTimeout(r, ms));
const rand = (a, b) => a + Math.random() * (b - a);

// ── 从 links.jsonl 取待补抓清单 ────────────────────────────────────────────
function loadTargets() {
  const rows = fs.readFileSync(path.join(OUT, 'links.jsonl'), 'utf8')
    .split('\n').filter(Boolean).map(l => JSON.parse(l));
  let t = rows
    .filter(r => FORCE || !['ok', 'attach'].includes(String(r.status)))
    .map(r => ({ tier: r.tier, name: r.name, url: r.url, prev: r.status }));
  // 证书验证失败的学报首页，浏览器能过（它会自己走 https 修正）
  t.push({ tier: 'L2', name: '咸阳师范学院学报（知网采编平台）',
           url: 'https://www.xysf.cbpt.cnki.net/', prev: 'ssl' });
  if (ONLY) t = t.filter(x => x.url.includes(ONLY) || x.name.includes(ONLY));
  return t;
}

// ── 页面内正文提取：候选容器打分，取「文字多、链接占比低」的那块 ────────────
const EXTRACT = () => {
  // 先剥掉脚本/样式/页头：它们的 textContent 是 JS 代码，会被误当成正文
  document.querySelectorAll('script,style,noscript,svg,head,iframe').forEach(e => e.remove());
  const TAGS = 'article,section,main,div,td,ul,ol';
  const bad = /^(nav|menu|footer|header|breadcrumb|sidebar|comment|share|related|copyright)/i;
  const cand = [];
  for (const el of document.querySelectorAll(TAGS)) {
    const cls = `${el.className || ''} ${el.id || ''}`;
    if (bad.test(cls)) continue;
    const t = (el.innerText || '').trim();
    if (t.length < 80) continue;
    const linkLen = [...el.querySelectorAll('a')].reduce((s, a) => s + (a.innerText || '').length, 0);
    const density = 1 - Math.min(linkLen / t.length, 1);
    // 分数偏向「文字多」但惩罚「大半是链接的导航块」
    cand.push({ text: t, score: t.length * Math.pow(density, 1.5) });
  }
  cand.sort((a, b) => b.score - a.score);
  const best = cand[0];

  const title = (document.querySelector('h1')?.innerText || document.title || '').trim();
  // 噪声行：含标签、JS 变量声明、函数/箭头、HTML 属性、模板串 —— 一律砍掉
  const noise = /^[<]|<\/?[a-z]+ |var |function\s*\(|=>|class\s*=|id\s*=|window\.|appOwner|i18n|fetch\(|NowChannelId|channelId|pChannelId/;
  const clean = txt => txt.split('\n')
    .map(s => s.replace(/\s+/g, ' ').trim())
    .filter(s => {
      if (!s) return false;
      if (noise.test(s)) return false;
      if (s.length > 14) return true;
      if (/[。，；：！？、，,.;:!?]/.test(s)) return true;
      return false;
    }).join('\n');

  // 反爬/验证页特征，供上层判断要不要等人工
  const body = document.body?.innerText || '';
  const blocked = /(安全验证|人机验证|滑动验证|验证码|访问过于频繁|请开启JavaScript|Just a moment|访问受限)/.test(body)
    && body.length < 3000;
  return { title, text: clean(best?.text || body), rawLen: body.length, blocked };
};

async function humanize(page) {
  // 随机鼠标轨迹 + 分段滚动 + 随机停留：模拟真人阅读，触发懒加载
  const { width, height } = page.viewportSize() || { width: 1440, height: 900 };
  let x = rand(200, width - 200), y = rand(150, height - 250);
  for (let i = 0; i < 6; i++) {
    x += rand(-160, 160); y += rand(-90, 120);
    await page.mouse.move(Math.max(5, Math.min(width - 5, x)),
                          Math.max(5, Math.min(height - 5, y)), { steps: rand(8, 20) | 0 });
    await sleep(rand(80, 260));
  }
  const steps = 3 + (Math.random() * 4 | 0);
  for (let i = 0; i < steps; i++) {
    await page.mouse.wheel(0, rand(350, 800));
    await sleep(rand(320, 900));
  }
  await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'instant' }));
  await sleep(rand(300, 700));
}

function slug(name, url) {
  const base = (name || 'untitled').replace(/[\\/:*?"<>|\s]+/g, '_').slice(0, 60);
  return `${base}_${crypto.createHash('md5').update(url).digest('hex').slice(0, 8)}`;
}

(async () => {
  const targets = loadTargets();
  if (!targets.length) { console.log('没有待补抓条目'); return; }
  console.log(`待补抓 ${targets.length} 条：`);
  targets.forEach((t, i) => console.log(`  ${i + 1}. [${t.prev}] ${t.name}`));

  fs.mkdirSync(path.join(OUT, 'docs'), { recursive: true });
  fs.mkdirSync(RAW, { recursive: true });

  const ctx = await chromium.launchPersistentContext(path.join(HERE, 'edge_profile'), {
    executablePath: EDGE,
    headless: HEADLESS,
    ignoreHTTPSErrors: true,   // 知网采编平台证书 CN 不匹配，放行
    viewport: { width: 1440, height: 900 },
    locale: 'zh-CN',
    timezoneId: 'Asia/Shanghai',
    userAgent: UA,
    args: ['--disable-blink-features=AutomationControlled', '--start-maximized'],
  });
  // 抹掉最容易被检测的两个指纹
  await ctx.addInitScript(() => {
    Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
    Object.defineProperty(navigator, 'languages', { get: () => ['zh-CN', 'zh', 'en'] });
  });

  const page = ctx.pages()[0] || await ctx.newPage();
  const results = [];

  for (const t of targets) {
    const started = Date.now();
    const rec = { tier: t.tier, name: t.name, url: t.url, status: '', chars: 0, file: '', note: '' };
    try {
      const host = new URL(t.url).host;
      // 同域先回入口页暖 cookie，很多 WAF/412 中间件靠这一步放行
      if (/chsi\.com\.cn/.test(host)) {
        // 学信网：必须先进「院校库」列表拿风控 Cookie，再带 Referer 进详情页
        await page.context().clearCookies().catch(() => {});
        await page.goto('https://gaokao.chsi.com.cn/sch/', { waitUntil: 'domcontentloaded', timeout: 45000 })
          .catch(() => {});
        await sleep(rand(1500, 2500));
        await page.setExtraHTTPHeaders({ Referer: 'https://gaokao.chsi.com.cn/sch/' });
      } else if (/moe\.gov\.cn|baike\.baidu\.com/.test(host)) {
        await page.goto(`${new URL(t.url).protocol}//${host}/`, { waitUntil: 'domcontentloaded', timeout: 45000 })
          .catch(() => {});
        await sleep(rand(800, 1600));
      }
      const resp = await page.goto(t.url, { waitUntil: 'domcontentloaded', timeout: 60000 });
      rec.http = resp?.status() ?? 0;
      await sleep(rand(1200, 2200));
      await humanize(page);
      await page.waitForLoadState('networkidle', { timeout: 15000 }).catch(() => {});

      let ex = await page.evaluate(EXTRACT);

      // 撞验证页：可见模式下给人 90 秒手动过，过完继续
      if (ex.blocked && !HEADLESS) {
        console.log(`  ⚠ 疑似验证页，等你手动处理（90s）：${t.name}`);
        for (let i = 0; i < 45; i++) {
          await sleep(2000);
          ex = await page.evaluate(EXTRACT);
          if (!ex.blocked && ex.text.length > 200) break;
        }
      }

      const html = await page.content();
      fs.writeFileSync(path.join(RAW, slug(t.name, t.url) + '.html'), html, 'utf8');

      const text = ex.text;
      rec.title = ex.title;
      rec.chars = text.length;
      rec.blocked = !!ex.blocked;
      rec.elapsed_ms = Date.now() - started;

      if ([401, 403, 412, 429, 503].includes(rec.http)) {
        rec.status = 'blocked';
        rec.note = `反爬拦截（HTTP ${rec.http}）`;
      } else if (text.length < 40) {
        rec.status = 'index';
        rec.note = '正文过短（导航页/纯列表），未入库';
      } else {
        const fn = slug(ex.title || t.name, t.url) + '.txt';
        fs.writeFileSync(path.join(OUT, 'docs', fn), text, 'utf8');
        rec.status = 'ok';
        rec.file = 'docs/' + fn;
        rec.note = '浏览器补抓（真实 Edge + 拟人操作）';
      }
      console.log(`  ${rec.status === 'ok' ? '✓' : '·'} ${text.length} 字  ${t.name}`);
    } catch (e) {
      rec.status = 'error';
      rec.note = String(e.message || e).split('\n')[0].slice(0, 160);
      rec.elapsed_ms = Date.now() - started;
      console.log(`  ✗ ${t.name} → ${rec.note}`);
    }
    results.push(rec);
  }

  // 按 url 累积写入（多次运行不互相覆盖，便于事后统一合并入库）
  const rp = path.join(HERE, 'result.json');
  let all = {};
  try { for (const r of JSON.parse(fs.readFileSync(rp, 'utf8'))) all[r.url] = r; } catch {}
  for (const r of results) all[r.url] = r;
  fs.writeFileSync(rp, JSON.stringify(Object.values(all), null, 2), 'utf8');
  await ctx.close();

  const ok = results.filter(r => r.status === 'ok').length;
  console.log(`\n完成：成功 ${ok} / ${results.length}，明细见 tools/browser_fetch/result.json`);
})();
