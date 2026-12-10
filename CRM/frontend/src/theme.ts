/**
 * 设计令牌（Ant Design ThemeConfig）。
 *
 * 全站唯一皮肤入口：配色、圆角、字号、控件高度、组件级 token 都在这里。
 * 改色只需改本文件 `BRAND` 与 styles.css 的 :root 变量（两处必须同值）。
 *
 * 取值约定（2026-12 定稿：墨黑为主、赭橙为辅）：
 * - 主操作一律墨黑（跟登录页按钮同色），彩色只用在「强调」：链接、选中、焦点环、图表首色。
 * - 赭橙 #B4551F 取自登录页那张日出照片的暖调，全站只此一处彩色。
 * - 背景是极浅暖灰，不用纯白铺满，避免大面积刺眼。
 * - 圆角一套：4（小控件内元素）/ 6（按钮、输入）/ 10（卡片、容器）。
 * - 不用渐变、不用紫色，阴影只有两档。
 */

import type { ThemeConfig } from "antd";

export const BRAND = {
  /** 主操作色（墨黑）。与 styles.css `--ink` 同值。 */
  ink: "#16181B",
  inkHover: "#2A2D31",
  /** 强调色（赭橙）。与 styles.css `--accent` 同值。 */
  accent: "#B4551F",
  accentInk: "#8E3F16",
  accentWeak: "#FBEEE6",

  ink2: "#4F5457",
  muted: "#6E7276",
  faint: "#9EA2A4",
  line: "#E6E4DE",
  ground: "#F6F5F2",
  surface: "#ffffff",
  surface2: "#FBFAF8",
} as const;

const FONT_STACK =
  '"PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", -apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif';

export const appTheme: ThemeConfig = {
  token: {
    colorPrimary: BRAND.ink,
    colorInfo: BRAND.ink,
    colorSuccess: "#2E7A4F",
    colorWarning: "#9A6516",
    colorError: "#A63D33",
    colorLink: BRAND.accent,
    colorLinkHover: BRAND.accentInk,
    colorLinkActive: BRAND.accentInk,

    colorText: BRAND.ink,
    colorTextSecondary: BRAND.ink2,
    colorTextTertiary: BRAND.muted,
    colorTextQuaternary: BRAND.faint,
    colorTextHeading: BRAND.ink,

    colorBorder: "#DFDCD4",
    colorBorderSecondary: "#ECEAE4",
    colorBgLayout: BRAND.ground,
    colorBgContainer: BRAND.surface,
    colorBgElevated: BRAND.surface,
    colorFillAlter: BRAND.surface2,
    colorFillSecondary: "#F1EFEA",

    fontFamily: FONT_STACK,
    fontSize: 14,
    fontSizeHeading1: 22,
    fontSizeHeading2: 18,
    fontSizeHeading3: 16,
    fontSizeHeading4: 15,
    fontSizeHeading5: 14,
    lineHeight: 1.6,

    borderRadius: 6,
    borderRadiusLG: 10,
    borderRadiusSM: 4,
    borderRadiusXS: 4,

    controlHeight: 34,
    controlHeightSM: 28,
    controlHeightLG: 40,

    wireframe: false,
    boxShadow: "0 1px 2px rgba(22, 24, 27, 0.05)",
    boxShadowSecondary: "0 10px 30px -14px rgba(22, 24, 27, 0.22)",
    boxShadowTertiary: "0 1px 2px rgba(22, 24, 27, 0.04)",
  },

  components: {
    Layout: {
      headerBg: BRAND.surface,
      headerHeight: 52,
      headerPadding: "0 20px",
      siderBg: BRAND.surface2,
      bodyBg: BRAND.ground,
      triggerBg: BRAND.surface2,
      triggerColor: BRAND.ink2,
    },
    Menu: {
      itemBg: "transparent",
      subMenuItemBg: "transparent",
      itemColor: BRAND.ink2,
      itemHoverColor: BRAND.ink,
      itemHoverBg: "#F0EEE9",
      itemSelectedColor: BRAND.ink,
      itemSelectedBg: "#EFEDE7",
      itemHeight: 34,
      itemMarginInline: 8,
      itemBorderRadius: 6,
      iconSize: 15,
      collapsedIconSize: 16,
      groupTitleColor: BRAND.muted,
      groupTitleFontSize: 12,
      activeBarWidth: 0,
    },
    Table: {
      headerBg: "transparent",
      headerColor: BRAND.muted,
      headerSplitColor: "transparent",
      headerBorderRadius: 0,
      borderColor: "#ECEAE4",
      rowHoverBg: "#FAF9F6",
      cellPaddingBlock: 10,
      cellPaddingInline: 12,
      footerBg: "transparent",
    },
    Button: {
      fontWeight: 500,
      primaryShadow: "none",
      defaultShadow: "none",
      dangerShadow: "none",
      defaultBorderColor: "#DFDCD4",
      defaultColor: BRAND.ink2,
    },
    Card: {
      borderRadiusLG: 10,
      paddingLG: 20,
      headerBg: "transparent",
      headerFontSize: 15,
    },
    Modal: {
      borderRadiusLG: 12,
      titleFontSize: 16,
      paddingContentHorizontalLG: 24,
    },
    Drawer: {
      footerPaddingBlock: 12,
      footerPaddingInline: 20,
    },
    Tag: {
      defaultBg: "#F1EFEA",
      defaultColor: BRAND.ink2,
      borderRadiusSM: 4,
      fontSizeSM: 12,
      lineHeightSM: 1.6,
    },
    Input: { activeShadow: `0 0 0 3px ${BRAND.ink}14`, paddingInline: 10 },
    InputNumber: { activeShadow: `0 0 0 3px ${BRAND.ink}14` },
    Select: { optionSelectedBg: "#EFEDE7", optionSelectedColor: BRAND.ink },
    Pagination: { itemActiveBg: "#EFEDE7" },
    Tabs: { itemColor: BRAND.ink2, itemSelectedColor: BRAND.ink, inkBarColor: BRAND.ink, titleFontSize: 14 },
    Badge: { fontSizeSM: 10 },
    Tooltip: { colorBgSpotlight: "#26292C" },
    Form: { labelColor: BRAND.ink2, labelFontSize: 13, verticalLabelPadding: "0 0 6px" },
    Descriptions: { labelBg: BRAND.surface2, titleMarginBottom: 12 },
    Empty: { colorTextDescription: BRAND.muted },
  },
};

export default appTheme;
