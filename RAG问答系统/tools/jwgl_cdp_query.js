// 加载 KINGOSOFT 查询页 -> 执行点击JS(自动检索) -> 等待 -> 读取所有 frame 文本
const { spawn } = require('child_process');
const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = 9334;
const CHROME = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const PROFILE = path.join(__dirname, '_chrome_profile2');
const COOKIE = process.env.JWGL_COOKIE || '';
const OUTDIR = path.join(__dirname, '_rendered');
if (!fs.existsSync(OUTDIR)) fs.mkdirSync(OUTDIR, { recursive: true });

const eq = COOKIE.indexOf('=');
const ckName = eq >= 0 ? COOKIE.slice(0, eq) : 'JSESSIONID';
const ckVal = eq >= 0 ? COOKIE.slice(eq + 1) : '';

function httpJson(p) {
  return new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port: PORT, path: p, method: 'GET' }, (res) => {
      let d = ''; res.on('data', c => d += c);
      res.on('end', () => { try { resolve(JSON.parse(d)); } catch (e) { resolve(d); } });
    });
    req.on('error', reject); req.end();
  });
}
const sleep = ms => new Promise(r => setTimeout(r, ms));

class Cdp {
  constructor(u) { this.wsUrl = u; this.id = 0; this.pending = new Map(); }
  connect() {
    return new Promise((res, rej) => {
      this.ws = new WebSocket(this.wsUrl);
      this.ws.onopen = () => res();
      this.ws.onerror = e => rej(e);
      this.ws.onmessage = ev => {
        let m; try { m = JSON.parse(ev.data); } catch (e) { return; }
        if (m.id && this.pending.has(m.id)) {
          const { resolve, reject } = this.pending.get(m.id); this.pending.delete(m.id);
          if (m.error) reject(new Error(JSON.stringify(m.error))); else resolve(m.result);
        }
      };
    });
  }
  send(method, params = {}) {
    const id = ++this.id;
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      this.ws.send(JSON.stringify({ id, method, params }));
      setTimeout(() => { if (this.pending.has(id)) { this.pending.delete(id); reject(new Error('timeout ' + method)); } }, 40000);
    });
  }
  close() { try { this.ws.close(); } catch (e) {} }
}

async function main() {
  const jobsFile = process.env.JWGL_JOBS_FILE || '';
  const items = JSON.parse(jobsFile ? fs.readFileSync(jobsFile, 'utf-8') : (process.env.JWGL_JOBS || '[]'));
  const proc = spawn(CHROME, [
    `--remote-debugging-port=${PORT}`, `--user-data-dir=${PROFILE}`,
    '--headless=new', '--no-first-run', '--no-default-browser-check',
    '--disable-gpu', '--no-sandbox', '--disable-dev-shm-usage',
    '--ignore-certificate-errors', 'about:blank'
  ], { stdio: 'ignore' });

  let ver = null;
  for (let i = 0; i < 40; i++) { try { ver = await httpJson('/json/version'); break; } catch (e) { await sleep(500); } }
  if (!ver) { console.log('debug port not up'); proc.kill(); process.exit(1); }
  console.log('chrome up:', ver.Browser);

  const targets = await httpJson('/json');
  const pageT = targets.find(t => t.type === 'page');
  if (!pageT) { console.log('no page'); proc.kill(); process.exit(1); }

  const cdp = new Cdp(pageT.webSocketDebuggerUrl);
  await cdp.connect();
  await cdp.send('Page.enable');
  await cdp.send('Runtime.enable');
  await cdp.send('Network.enable');
  if (ckVal) await cdp.send('Network.setCookie', { name: ckName, value: ckVal, domain: 'jwgl.xync.edu.cn', path: '/' });
  console.log('cookie set:', ckName, 'len', ckVal.length);

  for (const it of items) {
    const { name, url, wait = 6000, referrer = '', clickJs = '', postWait = 9000 } = it;
    console.log(`\n=== [${name}] ${url}`);
    try {
      const nav = { url }; if (referrer) nav.referrer = referrer;
      await cdp.send('Page.navigate', nav);
    } catch (e) { console.log('nav err', e.message); }
    await sleep(wait);

    if (clickJs) {
      try {
        const r = await cdp.send('Runtime.evaluate', { expression: clickJs, returnByValue: true, awaitPromise: true });
        console.log('clickJs result:', JSON.stringify(r && r.result && r.result.value));
      } catch (e) { console.log('clickJs err', e.message); }
      await sleep(postWait);
    }

    // 读所有 frame（含 iframe）文本，isolated world 逐帧
    let tree = null;
    try { tree = await cdp.send('Page.getFrameTree'); } catch (e) {}
    const frames = [];
    (function walk(n) { if (!n) return; frames.push(n.frame); (n.childFrames || []).forEach(walk); })(tree && tree.frameTree);

    let all = [];
    for (const fr of frames) {
      try {
        const ctx = await cdp.send('Page.createIsolatedWorld', { frameId: fr.id, worldName: 'q' });
        const r = await cdp.send('Runtime.evaluate', {
          contextId: ctx.executionContextId,
          expression: 'document.body ? document.body.innerText : ""',
          returnByValue: true
        });
        const txt = (r && r.result && r.result.value) || '';
        if (txt.trim()) all.push(`--- frame: ${fr.url}\n${txt}`);
      } catch (e) {}
    }
    const out = all.join('\n\n');
    fs.writeFileSync(path.join(OUTDIR, name + '.txt'), out, 'utf-8');
    console.log('frames:', frames.length, 'textLen:', out.length);
    console.log(out.slice(0, 600).replace(/\n{3,}/g, '\n\n'));
  }

  cdp.close(); await sleep(400);
  try { proc.kill(); } catch (e) {}
  console.log('\nDONE');
}
main().catch(e => { console.error('FATAL', e); process.exit(1); });
