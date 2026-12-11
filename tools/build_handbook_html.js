/**
 * 把 系统技术手册.md 生成单文件 HTML 阅读版（左侧侧边栏目录）。
 * 用法：node tools/build_handbook_html.js
 * 依赖：frontend/node_modules/markdown-it（项目已有）
 */
const fs = require('fs')
const path = require('path')
const MarkdownIt = require('../frontend/node_modules/markdown-it')

const root = path.resolve(__dirname, '..')
const src = path.join(root, '系统技术手册.md')
const out = path.join(root, '系统技术手册.html')

const mdText = fs.readFileSync(src, 'utf8')
const md = new MarkdownIt({ html: true, linkify: true, typographer: false })

// 渲染前给标题加锚点：按文本生成稳定 id
let headingIdx = 0
md.core.ruler.push('heading_ids', (state) => {
  for (const token of state.tokens) {
    if (token.type !== 'heading_open') continue
    const inline = state.tokens[state.tokens.indexOf(token) + 1]
    const text = inline ? inline.content.replace(/<[^>]+>/g, '').trim() : ''
    let id = text
      .replace(/[`*_~\[\](){}#]/g, '')
      .replace(/[\s，。！？、：；"'"'"“”‘’（）《》【】…—～·,.]+/g, '-')
      .replace(/^-+|-+$/g, '')
      .slice(0, 60)
    if (!id) id = 'sec-' + (++headingIdx)
    token.attrSet('id', id)
    token.attrSet('class', 'md-heading')
  }
})

const bodyHtml = md.render(mdText)

const html = `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>高校智能问答与办事导航系统 · 技术手册</title>
<style>
  :root {
    --bg: #ffffff; --panel: #f7f8fa; --line: #e5e7eb; --text: #1f2430;
    --muted: #6b7280; --brand: #2563eb; --brand-soft: #eff6ff;
    --code-bg: #f3f4f6; --sidebar-w: 300px;
  }
  * { box-sizing: border-box; }
  html { scroll-behavior: smooth; }
  body { margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI",
        "PingFang SC", "Microsoft YaHei", sans-serif; color: var(--text);
        background: var(--bg); font-size: 15px; line-height: 1.75; }
  #sidebar {
    position: fixed; left: 0; top: 0; bottom: 0; width: var(--sidebar-w);
    background: var(--panel); border-right: 1px solid var(--line);
    display: flex; flex-direction: column; z-index: 10;
  }
  .side-head { padding: 18px 18px 12px; border-bottom: 1px solid var(--line); }
  .side-head h1 { margin: 0; font-size: 15px; font-weight: 700; line-height: 1.4; }
  .side-head p { margin: 6px 0 0; font-size: 11px; color: var(--muted); }
  #search { width: 100%; margin-top: 12px; padding: 7px 10px; font-size: 12px;
    border: 1px solid var(--line); border-radius: 6px; background: #fff; outline: none; }
  #search:focus { border-color: var(--brand); }
  #toc { flex: 1; overflow-y: auto; padding: 10px 8px 30px; }
  #toc a { display: block; color: var(--text); text-decoration: none;
    padding: 4px 8px; border-radius: 5px; font-size: 12.5px; line-height: 1.5;
    border-left: 2px solid transparent; }
  #toc a:hover { background: var(--brand-soft); color: var(--brand); }
  #toc a.active { background: var(--brand-soft); color: var(--brand);
    border-left-color: var(--brand); font-weight: 600; }
  #toc a.lv1 { font-weight: 700; margin-top: 10px; font-size: 13px; }
  #toc a.lv2 { padding-left: 18px; }
  #toc a.lv3 { padding-left: 32px; font-size: 12px; color: var(--muted); }
  #toc a.hide { display: none; }
  .side-foot { padding: 10px 18px; border-top: 1px solid var(--line);
    font-size: 11px; color: var(--muted); }
  #main { margin-left: var(--sidebar-w); padding: 36px 52px 100px;
    max-width: 1080px; }
  #main h1 { font-size: 28px; margin: 0 0 24px; padding-bottom: 14px;
    border-bottom: 2px solid var(--line); }
  #main h2 { font-size: 22px; margin: 46px 0 16px; padding: 8px 0 8px 14px;
    border-left: 4px solid var(--brand); }
  #main h3 { font-size: 18px; margin: 30px 0 12px; }
  #main h4 { font-size: 15px; margin: 22px 0 8px; color: #374151; }
  #main .md-heading { scroll-margin-top: 20px; }
  #main blockquote { margin: 16px 0; padding: 10px 18px; background: var(--brand-soft);
    border-left: 3px solid var(--brand); border-radius: 0 6px 6px 0; color: #374151; }
  #main blockquote p { margin: 6px 0; }
  #main pre { background: var(--code-bg); padding: 14px 18px; border-radius: 8px;
    overflow-x: auto; font-size: 13px; line-height: 1.6; }
  #main code { font-family: "SFMono-Regular", Consolas, "Liberation Mono", monospace;
    background: var(--code-bg); padding: 2px 5px; border-radius: 4px; font-size: 0.9em; }
  #main pre code { background: none; padding: 0; }
  #main table { border-collapse: collapse; width: 100%; margin: 16px 0; font-size: 13.5px; }
  #main th, #main td { border: 1px solid var(--line); padding: 8px 11px; text-align: left; }
  #main th { background: var(--panel); font-weight: 600; }
  #main tr:nth-child(even) td { background: #fafbfc; }
  #main hr { border: none; border-top: 1px solid var(--line); margin: 34px 0; }
  #main a { color: var(--brand); }
  #top { position: fixed; right: 24px; bottom: 24px; width: 38px; height: 38px;
    border: 1px solid var(--line); border-radius: 50%; background: #fff; color: var(--muted);
    cursor: pointer; box-shadow: 0 2px 8px rgba(0,0,0,.08); display: none; }
  #top:hover { color: var(--brand); border-color: var(--brand); }
  @media (max-width: 900px) {
    :root { --sidebar-w: 0px; }
    #sidebar { transform: translateX(-100%); transition: transform .2s; width: 280px; }
    #sidebar.open { transform: translateX(0); }
    #main { margin-left: 0; padding: 24px 18px 80px; }
    #menu { display: block !important; }
  }
  #menu { display: none; position: fixed; left: 12px; top: 12px; z-index: 20;
    width: 38px; height: 38px; border: 1px solid var(--line); border-radius: 8px;
    background: #fff; cursor: pointer; }
</style>
</head>
<body>
<button id="menu" title="目录">☰</button>
<aside id="sidebar">
  <div class="side-head">
    <h1>技术手册 · 目录</h1>
    <p>高校智能问答与办事导航系统</p>
    <input id="search" placeholder="筛选章节标题…" autocomplete="off">
  </div>
  <nav id="toc"></nav>
  <div class="side-foot">v3.0 精简版 · 2026-12-04</div>
</aside>
<main id="main">
${bodyHtml}
</main>
<button id="top" title="回到顶部">↑</button>
<script>
(function () {
  const main = document.getElementById('main')
  const toc = document.getElementById('toc')
  const heads = Array.from(main.querySelectorAll('h1,h2,h3'))
  heads.forEach((h, i) => {
    if (!h.id) h.id = 'sec-' + i
    const a = document.createElement('a')
    a.href = '#' + h.id
    a.textContent = h.textContent.replace(/\\s+/g, ' ').trim()
    a.className = 'lv' + h.tagName.slice(1)
    a.dataset.text = a.textContent.toLowerCase()
    toc.appendChild(a)
  })
  const links = Array.from(toc.querySelectorAll('a'))
  links.forEach(a => a.addEventListener('click', () => {
    if (window.innerWidth <= 900) document.getElementById('sidebar').classList.remove('open')
  }))

  // 滚动高亮：取视口顶部最近的标题
  let ticking = false
  function updateActive() {
    let active = heads[0]
    for (const h of heads) {
      if (h.getBoundingClientRect().top <= 120) active = h
      else break
    }
    links.forEach(a => a.classList.toggle('active', active && a.getAttribute('href') === '#' + active.id))
    document.getElementById('top').style.display = window.scrollY > 400 ? 'block' : 'none'
    ticking = false
  }
  window.addEventListener('scroll', () => {
    if (!ticking) { requestAnimationFrame(updateActive); ticking = true }
  }, { passive: true })
  updateActive()

  // 目录筛选
  document.getElementById('search').addEventListener('input', e => {
    const q = e.target.value.toLowerCase().trim()
    links.forEach(a => a.classList.toggle('hide', !!q && !a.dataset.text.includes(q)))
  })

  document.getElementById('menu').addEventListener('click', () => {
    document.getElementById('sidebar').classList.toggle('open')
  })
  document.getElementById('top').addEventListener('click', () => window.scrollTo({top: 0, behavior: 'smooth'}))
})()
</script>
</body>
</html>
`
fs.writeFileSync(out, html, 'utf8')
console.log('generated:', out, (Buffer.byteLength(html) / 1024).toFixed(1) + ' KB')
