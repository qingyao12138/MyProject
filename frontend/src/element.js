/**
 * Element Plus 的**按需注册**清单。
 *
 * 为什么不用 `app.use(ElementPlus)`：
 * 整包注册会把 Element Plus 全部组件 + 全部依赖（@vueuse、dayjs、lodash-es…）
 * 打进首屏，实测单个 chunk 到 974KB，而本项目只用到 27 个组件。
 *
 * 这里只列模板里真正出现的组件（`<el-xxx>`，2026-11-24 全量扫描 `src/**` 得到）。
 * **新增组件怎么办**：模板里写了 `<el-xxx>` 却没在这里登记，运行时会报
 * `Failed to resolve component: ElXxx`，页面该块空白但不崩。按报错补一行即可。
 * 反之，删组件时也要把这里对应行删掉，否则它仍会被打包。
 *
 * 注意：
 * - 样式仍走全量 CSS（`element-plus/dist/index.css`），所以不需要按需引 style；
 * - `ElMessage` / `ElMessageBox` / `ElNotification` 是**函数式调用**，各页面已自行
 *   `import { ElMessage } from 'element-plus'`，不在此登记；
 * - `v-loading` 指令由 main.js 里的 `app.use(ElLoading)` 单独安装。
 */
import {
  ElAlert,
  ElBadge,
  ElButton,
  ElCheckbox,
  ElDatePicker,
  ElDialog,
  ElDrawer,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElPagination,
  ElPopover,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
  ElUpload,
} from 'element-plus'

/** 组件名（PascalCase）→ 组件。Vue 会自动把模板里的 `<el-button>` 匹配到 `ElButton` */
export default {
  ElAlert,
  ElBadge,
  ElButton,
  ElCheckbox,
  ElDatePicker,
  ElDialog,
  ElDrawer,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElPagination,
  ElPopover,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
  ElUpload,
}
