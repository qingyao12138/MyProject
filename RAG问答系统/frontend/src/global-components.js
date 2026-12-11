/**
 * 管理页组件的**按需装载器**。
 *
 * 背景：27 个 Element Plus 组件里，表格 / 上传 / 日期选择器 / 标签页等 14 个
 * 只出现在管理页面。如果跟首屏组件一起注册，登录页和问答页也要白白下载它们
 * （实测 EP chunk 602KB）。这里把它们挪到 element-admin.js，首次进入管理页时
 * 才动态 import 并注册。
 *
 * 为什么用模块级变量存 app 而不从 main.js 导入：
 * main.js 会 import router，router 又要用这个函数，直接互相 import 会形成环。
 * 这里只保存一个引用，main.js 在 createApp 之后调 setApp 注入。
 */

let app = null
let loading = null

/** main.js 在 createApp() 之后调用一次 */
export function setApp(instance) {
  app = instance
}

/**
 * 注册管理页组件。重复调用只下载/注册一次。
 * 返回 Promise：路由守卫里 await 它，确保组件在目标页面渲染前就位。
 */
export function loadAdminComponents() {
  if (!app) return Promise.resolve()
  if (!loading) {
    loading = import('./element-admin.js')
      .then(({ default: adminComponents }) => {
        for (const [name, component] of Object.entries(adminComponents)) {
          app.component(name, component)
        }
      })
      .catch((err) => {
        // 下载失败时清掉缓存，下次导航可以重试；不阻断页面跳转
        loading = null
        console.error('[element] 管理页组件加载失败', err)
      })
  }
  return loading
}
