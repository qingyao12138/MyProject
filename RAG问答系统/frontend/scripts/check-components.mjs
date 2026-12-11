/**
 * 静态核对：模板里用到的 <el-xxx> / 图标，是否都在注册清单里登记了。
 *
 * 为什么需要：组件是按需注册的（src/element-core.js + src/element-admin.js），
 * 漏登记不会构建失败，只会在运行时控制台报 `Failed to resolve component: ElXxx`，
 * 页面那一块空白。跑这个脚本能在提交前发现。
 *
 * 用法：node scripts/check-components.mjs
 * 退出码：0 全部登记；1 有遗漏（打印清单）
 */
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const SRC = path.join(root, 'src')
const REGISTRY = ['src/element-core.js', 'src/element-admin.js', 'src/icons.js']

// 1. 收集 src 下所有 .vue / .js 的模板与脚本内容
function walk(dir, out = []) {
  for (const name of fs.readdirSync(dir)) {
    const p = path.join(dir, name)
    const st = fs.statSync(p)
    if (st.isDirectory()) walk(p, out)
    else if (/\.(vue|js)$/.test(name)) out.push(p)
  }
  return out
}

const files = walk(SRC)
// 注释里出现 <el-xxx> 不算使用（比如 main.js 里解释"为什么不用 <el-config-provider>"）。
// 扫之前把块注释与整行注释去掉，避免把说明文字当成组件。
const stripComments = (s) =>
  s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/^[ \t]*\/\/.*$/gm, '')

const sources = files
  .filter((f) => !REGISTRY.some((r) => f.endsWith(r.split('/').pop())))
  .map((f) => ({
    file: path.relative(root, f),
    text: stripComments(fs.readFileSync(f, 'utf8')),
  }))

const pascal = (kebab) =>
  'El' + kebab.split('-').map((s) => s[0].toUpperCase() + s.slice(1)).join('')

// 2. 模板里出现的 <el-xxx>
const usedComponents = new Set()
for (const { text } of sources) {
  for (const m of text.matchAll(/<el-([a-z0-9-]+)/g)) usedComponents.add(pascal(m[1]))
}

// 3. 注册清单里出现的组件名（两个文件合并）
const registered = new Set()
for (const rel of REGISTRY.filter((r) => r.includes('element-'))) {
  const text = stripComments(fs.readFileSync(path.join(root, rel), 'utf8'))
  for (const m of text.matchAll(/\b(El[A-Z][A-Za-z]*)\b/g)) registered.add(m[1])
}

const missingComponents = [...usedComponents].filter((n) => !registered.has(n)).sort()

// 4. 图标：模板里 <Search /> 这种单标签，对照 icons.js 的导出
const iconsText = fs.readFileSync(path.join(root, 'src/icons.js'), 'utf8')
const iconExports = new Set(
  [...iconsText.matchAll(/\b([A-Z][A-Za-z0-9]+),/g)].map((m) => m[1]),
)
const usedIcons = new Set()
for (const { text } of sources) {
  for (const m of text.matchAll(/<([A-Z][A-Za-z0-9]+)\s*\/>/g)) usedIcons.add(m[1])
}
const missingIcons = [...usedIcons]
  .filter((n) => !iconExports.has(n))
  // 自定义组件（大驼峰但不来自图标库）不算遗漏：只在 icons.js 有同名导出时才需要
  .filter((n) => !/^(RouterView|RouterLink)$/.test(n))

console.log(`扫描文件        ${files.length} 个`)
console.log(`模板用到的组件  ${usedComponents.size} 个：${[...usedComponents].sort().join(' ')}`)
console.log(`已登记组件      ${registered.size} 个`)
console.log(`模板用到的图标  ${usedIcons.size} 个`)

if (missingComponents.length) {
  console.error(`\n[FAIL] 有组件没登记：${missingComponents.join(' ')}`)
  console.error('       首屏用得上 → src/element-core.js；只在管理页用 → src/element-admin.js')
  process.exit(1)
}
if (missingIcons.length) {
  console.warn(`\n[WARN] 这些大驼峰标签不在 icons.js 里（若是自定义组件可忽略）：${missingIcons.join(' ')}`)
}
console.log('\n[OK] 模板用到的 Element Plus 组件全部已登记')
