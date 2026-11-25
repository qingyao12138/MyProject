import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  build: {
    // 单块告警阈值。默认 500KB，这里放到 650：
    // element-plus chunk 实测 602KB（gzip 196KB），里面是 27 个真正在用的组件
    // （表格 + 表单 + 选择器 + 日期 + 上传占了绝大部分），再拆只是把同样的字节
    // 挪到另一个文件，不会减少首屏下载量，反而多一次请求。
    // 保留告警本身的意义：哪天有人把整包 Element Plus 又 import 回来，块会涨到
    // 900KB+，这条告警会重新出现。
    chunkSizeWarningLimit: 650,
    // 分块策略：把"不随业务代码变化"的第三方库拆成独立 chunk。
    //
    // 目的不是让总字节数变小（总量基本不变），而是两件实际的事：
    //   1. 缓存：改一行业务代码，用户只需重新下载 app 那一个 chunk，
    //      不必把 600KB 的 Element Plus 再下一次；
    //   2. 并行：浏览器对多个 chunk 并发下载，首屏不用等一个大文件。
    //
    // 为什么不用常见的 manualChunks 写法：本项目是 Vite 8（rolldown 内核），
    // 分块配置在 output.codeSplitting.groups。
    //
    // 组之间按 priority 抢模块：数值大的先挑，被挑走的模块不会重复出现在别的组。
    // test 里的路径分隔符统一写 [\\/]，Windows 下 '/' 与 '\' 都能匹配。
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            // 注意：这里**故意不给 element-plus 分组**。
            // 2026-11-25 之前有一条 test 匹配 element-plus 的规则，把 EP 全部模块
            // 硬合进一个 602KB 的 chunk —— 结果是管理页才用的表格/上传/日期选择器
            // 也被 http 预加载到首屏，element-core.js / element-admin.js 的拆分白做。
            // 交给打包器按引用图自然切：首屏组件进入口链，管理页组件只挂在动态
            // import 的 chunk 上。
            // 框架本体：vue / 路由 / 状态管理，升级频率远低于业务代码
            {
              name: 'vue-core',
              test: /node_modules[\\/](vue|@vue|vue-router|pinia)[\\/]/,
              priority: 20,
            },
            // Markdown 渲染链路（问答页用），连同它的小依赖一起
            {
              name: 'markdown',
              test: /node_modules[\\/](markdown-it|linkify-it|mdurl|uc\.micro|entities|punycode\.js)[\\/]/,
              priority: 15,
            },
            { name: 'axios', test: /node_modules[\\/]axios[\\/]/, priority: 15 },
            // 兜底：其余第三方依赖。minSize 让"只有几 KB 的库"不单独成块，
            // 否则会多出几十个几百字节的请求，反而更慢。
            // 负向断言把 element-plus / @element-plus 排除掉，否则它们会被这里
            // 收进 vendor，而 vendor 是首屏预加载的
            {
              name: 'vendor',
              test: /node_modules[\\/](?!(@?element-plus)[\\/])/,
              priority: 1,
              minSize: 20 * 1024,
            },
          ],
        },
      },
    },
  },
})
