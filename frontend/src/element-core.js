/**
 * Element Plus 的**首屏常驻**组件清单。
 *
 * 为什么不用 `app.use(ElementPlus)`：
 * 整包注册会把 Element Plus 全部组件 + 全部依赖（@vueuse、dayjs、lodash-es…）
 * 打进首屏，实测单个 chunk 到 974KB，而本项目只用到 27 个组件。
 *
 * 为什么还要再拆一次（2026-11-25）：
 * 27 个组件全量注册时，登录页 / 问答页也要下载表格、上传、日期选择器这些
 * 只有管理页面才用的组件。现在按「首屏用不用得上」分成两组：
 *   - 本文件：登录、注册、主框架、问答页用到的 13 个 → main.js 里立即注册
 *   - element-admin.js：其余 14 个 → 首次进入管理页面时动态加载（见 router/index.js）
 *
 * **新增组件怎么办**：先判断首屏（登录 / 问答）用不用得上——
 *   用得上 → 加到本文件；
 *   只在管理页用 → 加到 element-admin.js。
 * 漏加会报 `Failed to resolve component: ElXxx`，页面该块空白但不崩。
 * 改完跑 `node scripts/check-components.mjs` 静态核对。
 *
 * 注意：
 * - 样式仍走全量 CSS（`element-plus/dist/index.css`）；
 * - `ElMessage` / `ElMessageBox` / `ElNotification` 是**函数式调用**，各页面自行
 *   `import { ElMessage } from 'element-plus'`，不在此登记；
 * - `v-loading` 指令由 main.js 里的 `app.use(ElLoading)` 单独安装。
 */
import {
  ElButton,
  ElCascader,
  ElDialog,
  ElDrawer,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElOptionGroup,
  ElPopover,
  ElSelect,
} from 'element-plus'

/** 组件名（PascalCase）→ 组件。Vue 会自动把模板里的 `<el-button>` 匹配到 `ElButton` */
export default {
  ElButton,
  ElCascader,
  ElDialog,
  ElDrawer,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElOptionGroup,
  ElPopover,
  ElSelect,
}
