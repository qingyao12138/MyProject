import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElLoading, provideGlobalConfig } from 'element-plus'
import zhCn from 'element-plus/dist/locale/zh-cn.mjs'
import 'element-plus/dist/index.css'

import App from './App.vue'
import router from './router'
import icons from './icons'
import components from './element'
import './style.css'

const app = createApp(App)

// 只注册实际用到的图标（清单在 src/icons.js，含"新增图标怎么加"的说明）。
// 原来这里是 `import * as` 全量注册：293 个图标全进首屏包，其中 250 个永远用不到。
for (const [name, component] of Object.entries(icons)) {
  app.component(name, component)
}

// 按需注册用到的 Element Plus 组件（清单在 src/element.js）。
// 原来 `app.use(ElementPlus)` 是整包引入，实测让首屏 chunk 到 974KB。
for (const [name, component] of Object.entries(components)) {
  app.component(name, component)
}

// v-loading 指令：不能靠组件注册拿到，必须单独安装这个插件
app.use(ElLoading)

// 中文 locale 挂到**应用级**（等价于 app.use(ElementPlus, { locale }) 里那一步）。
// 为什么不用 <el-config-provider> 包一层：ElMessageBox / ElMessage 是函数式创建，
// 只继承 app 级 provide，组件树里的 provide 到不了它们——按钮会退回英文 OK/Cancel。
provideGlobalConfig({ locale: zhCn }, app, true)

app.use(createPinia())
app.use(router)

app.mount('#app')
