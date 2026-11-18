// 零依赖 Chrome CDP 渲染：抓渲染后文本 + 所有链接(onclick/href)，用于定位菜单(menucode/真实URL)
const { spawn } = require('child_process');
const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = 9334;
const CHROME = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const PROFILE = path.join(__dirname, '_chrome_profile_menu');
const COOKIE = process.env.JWGL_COOKIE || '';
const OUTDIR = path.join(__dirname, '_rendered');
if (!fs.existsSync(OUTDIR)) fs.mkdirSync(OUTDIR, { recursive: true });

const [ckName, ckVal] = (COOKIE.split('=').length >= 2) ? [COOKIE.split('=')[0], COOKIE.split('=').slice(1).join('=')] : ['JSESSIONID', ''];

function httpJson(pathname) {
  return new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port: PORT, path: pathname, method: 'GET' }, (res) => {
      let d = '';
      res.on('data', c => d += c);
      res.on('end', () => { try { resolve(JSON.parse(d)); } catch (e) { resolve(d); } });
    });
    req.on('error', reject);
    req.end();
  });
}
function sleep(ms) { return new Promise(r => setTimeout(r, ms)); }

class Cdp {
  constructor(wsUrl) { this.wsUrl = wsUrl; this.id = 0; this.pending = new Map(); }
  connect() {
    return new Promise((resolve, reject) => {
      this.ws = new WebSocket(this.wsUrl);
      this.ws.onopen = () => resolve();
      this.ws.onerror = (e) => reject(e);
      this.ws.onmessage = (ev) => {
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
      setTimeout(() => { if (this.pending.has(id)) { this.pending.delete(id); reject(new Error('timeout ' + method)); } }, 30000);
    });
  }
  close() { try { this.ws.close(); } catch (e) {} }
}

async function captureFrame(cdp, fr) {
  const ctx = await cdp.send('Page.createIsolatedWorld', { frameId: fr.id, worldName: 'w' });
  // 文本（与可用的原始脚本一致）
  const re = await cdp.send('Runtime.evaluate', {
    contextId: ctx.executionContextId,
    returnByValue: true,
    expression: 'document.body ? document.body.innerText : ""'
  });
  const txt = (re && re.result && re.result.value) || '';
  // 链接
  let links = [];
  try {
    const rl = await cdp.send('Runtime.evaluate', {
      contextId: ctx.executionContextId,
      returnByValue: true,
      expression: `(function(){var a=document.getElementsByTagName('a');var o=[];for(var i=0;i<a.length;i++){var t=(a[i].innerText||a[i].textContent||'').replace(/\\s+/g,' ').trim();var h=a[i].getAttribute('href')||'';var c=a[i].getAttribute('onclick')||'';if(t||c||(h&&h.indexOf('javascript')<0&&h!=='#')){o.push({t:t,h:h,c:c});}}return o;})()`
    });
    links = (rl && rl.result && rl.result.value) || [];
  } catch (e) {}
  return { txt: txt, links: links, url: fr.url };
}

async function main() {
  const urls = JSON.parse(process.env.JWGL_URLS || '[]');
  console.log('launch chrome...');
  const proc = spawn(CHROME, [
    `--remote-debugging-port=${PORT}`, `--user-data-dir=${PROFILE}`,
    '--headless=new', '--no-first-run', '--no-default-browser-check',
    '--disable-gpu', '--no-sandbox', '--disable-dev-shm-usage',
    '--ignore-certificate-errors', 'about:blank'
  ], { stdio: 'ignore' });

  let ver = null;
  for (let i = 0; i < 40; i++) {
    try { ver = await httpJson('/json/version'); break; } catch (e) { await sleep(500); }
  }
  if (!ver) { console.log('chrome debug port not up'); proc.kill(); process.exit(1); }
  console.log('chrome up:', ver.Browser);

  const targets = await httpJson('/json');
  const pageT = targets.find(t => t.type === 'page');
  if (!pageT) { console.log('no page target'); proc.kill(); process.exit(1); }

  const cdp = new Cdp(pageT.webSocketDebuggerUrl);
  await cdp.connect();
  await cdp.send('Page.enable');
  await cdp.send('Runtime.enable');
  await cdp.send('Network.enable');
  if (ckVal) await cdp.send('Network.setCookie', { name: ckName, value: ckVal, domain: 'jwgl.xync.edu.cn', path: '/' });
  console.log('cookie set:', ckName, 'len', ckVal.length);

  for (const item of urls) {
    const { name, url, wait = 7000, referrer = '' } = item;
    console.log(`\n=== [${name}] ${url}${referrer ? ' ref=' + referrer : ''}`);
    try {
      const nav = { url };
      if (referrer) nav.referrer = referrer;
      await cdp.send('Page.navigate', nav);
    } catch (e) { console.log('navigate err', e.message); }
    await sleep(wait);
    let tree = null;
    try { tree = await cdp.send('Page.getFrameTree'); } catch (e) {}
    const frames = [];
    (function walk(n) { if (!n) return; frames.push(n.frame); (n.childFrames || []).forEach(walk); })(tree && tree.frameTree);
    let all = [], allLinks = [];
    for (const fr of frames) {
      try {
        const v = await captureFrame(cdp, fr);
        if (v) {
          if (v.txt && v.txt.trim()) all.push(`--- frame: ${v.url}\n${v.txt}`);
          (v.links || []).forEach(l => allLinks.push({ frame: v.url, ...l }));
        }
      } catch (e) {}
    }
    const out = all.join('\n\n');
    const linkTxt = allLinks.map(l => `[${(l.t||'').slice(0,30)}] href=${(l.h||'').slice(0,80)} onclick=${(l.c||'').slice(0,80)}`).join('\n');
    fs.writeFileSync(path.join(OUTDIR, name + '.txt'), out + '\n\n===== LINKS =====\n' + linkTxt, 'utf-8');
    fs.writeFileSync(path.join(OUTDIR, name + '_links.json'), JSON.stringify(allLinks, null, 2), 'utf-8');
    console.log('frames:', frames.length, 'text len:', out.length, 'links:', allLinks.length);
    console.log(out.slice(0, 300).replace(/\n{2,}/g, '\n'));
  }

  cdp.close();
  await sleep(500);
  try { proc.kill(); } catch (e) {}
  console.log('\nDONE');
}
main().catch(e => { console.error('FATAL', e); process.exit(1); });
