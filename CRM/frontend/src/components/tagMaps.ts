/** 状态/等级/类别 文案与颜色映射集中地（04 §4：避免各页自定义）。
 *
 * 字典类字段（来源/行业/阶段/角色/方式）走 <DictText>，此处放状态机类固定取值。
 */

export interface TagMeta {
  label: string;
  color?: string;
}

export const CUSTOMER_STATUS: Record<string, TagMeta> = {
  active: { label: "活跃", color: "green" },
  lost: { label: "流失", color: "red" },
  frozen: { label: "冻结", color: "default" },
};

// R19：ORDER_STATUS 已随订单状态机删除——订单只区分 pay_status(unpaid/paid)
export const OPP_STATUS: Record<string, TagMeta> = {
  open: { label: "进行中", color: "blue" },
  won: { label: "已赢单", color: "green" },
  lost: { label: "已输单", color: "red" },
};

export const DELIVERY_STATUS: Record<string, TagMeta> = {
  pending: { label: "待交付", color: "default" },
  delivering: { label: "交付中", color: "orange" },
  delivered: { label: "已交付", color: "green" },
  cancelled: { label: "已取消", color: "red" },
};

export const DELIVERY_CATEGORY: Record<string, TagMeta> = {
  pioneer: { label: "开荒", color: "purple" },
  repurchase: { label: "复购", color: "cyan" },
};

/** 查映射，查不到回退原值（防新值露空白）。 */
export function meta(map: Record<string, TagMeta>, key?: string | null): TagMeta {
  if (!key) return { label: "-" };
  return map[key] ?? { label: key };
}

/** R13 沟通内容（comm_checklist 18 项话题）标签配色：9 色循环两轮，近似 Base 单选标签色环。 */
export const CHECKLIST_COLOR: Record<string, string> = {
  i1: "purple", i2: "gold", i3: "magenta", i4: "green", i5: "cyan",
  i6: "blue", i7: "orange", i8: "geekblue", i9: "volcano",
  i10: "purple", i11: "gold", i12: "magenta", i13: "green", i14: "cyan",
  i15: "blue", i16: "orange", i17: "geekblue", i18: "volcano",
};

/** R13 六维评级档位文案（Base 单选选项「X级-描述」的描述部分）。 */
/** R13 六维档位文案——以用户提供的 Base 原公式为准（2026-10-13）。 */
export const RATING_TEXT: Record<string, Record<string, string>> = {
  rating_urgency: { A: "解决异议", B: "沟通方案", C: "意向培育" },
  rating_funding: { A: "敏感度低", B: "敏感度中", C: "敏感度强" },
  rating_decision: { A: "精准对接", B: "权重不明", C: "身份未定" },
  rating_company: { A: "赞美或尊重", B: "有感或认同", C: "轻视或无感" },
  rating_product: { A: "赞美或尊重", B: "有感或认同", C: "轻视或无感" },
  rating_personal: { A: "欣赏或尊重", B: "有感或认同", C: "轻视或无感" },
};
