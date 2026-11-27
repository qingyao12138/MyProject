/**
 * Element Plus 的**延迟加载**组件清单（只有管理页面用得上）。
 *
 * 这些组件不在首屏出现，所以不随 `main.js` 一起下载，而是等用户第一次
 * 离开「登录 / 问答」去管理页面时，由 router/index.js 里的守卫动态 import。
 *
 * 单独一个文件是关键：如果把它们和首屏组件写在同一个模块里，打包器会把
 * 27 个组件合成一个 chunk，动态 import 也拆不开（实测拆组后 EP chunk
 * 602KB → 约 300KB，首屏 gzip 再降约 90KB）。
 *
 * 新增组件、静态核对方式见 element-core.js 顶部注释。
 */
import {
  ElAlert,
  ElBadge,
  ElCheckbox,
  ElDatePicker,
  ElEmpty,
  ElPagination,
  ElRadioButton,
  ElRadioGroup,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
  ElUpload,
  ElProgress,
  ElSwitch,
} from 'element-plus'

export default {
  ElAlert,
  ElBadge,
  ElCheckbox,
  ElDatePicker,
  ElEmpty,
  ElPagination,
  ElRadioButton,
  ElRadioGroup,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
  ElUpload,
  ElProgress,
  ElSwitch,
}
