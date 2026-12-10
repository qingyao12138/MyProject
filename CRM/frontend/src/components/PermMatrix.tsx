/** R15：权限矩阵（模块分组的动作开关 + 每组一个生效范围）。

用户权限配置与角色模板配置共用本组件——两者的矩阵结构完全一致，
区别只在「是否展示字段权限页签」和「是否可编辑」。

- 生效范围（模块级）：仅本人 / 团队（本人+分管销售）/ 指定成员 / 全部；
- 动作开关：决定这个动作能不能做，开启时自动继承该组的生效范围；
- 线索池=公共池（纯开关）、产品库/仪表盘/审计/管理类无归属，不显示生效范围。
*/
import { useState } from "react";
import { Button, Select, Tabs, Typography } from "antd";

export const SCOPE_MODULES = new Set(["customers", "contacts", "activities", "opportunities", "orders", "deliveries"]);

export const SCOPE_LABELS: Record<string, string> = {
  none: "关闭", self: "仅本人", team: "团队", collab: "本人+协同", custom: "指定成员", all: "全部",
};
export const SCOPE_CHOICES = ["self", "team", "custom", "all"];

export interface PermGroup {
  mod: string;
  label: string;
  actions: { act: string; label: string; isRead?: boolean; isBool?: boolean }[];
}

export const PERM_MODULES: PermGroup[] = [
  { mod: "leads", label: "线索池", actions: [
    { act: "read", label: "查看", isBool: true },
    { act: "create", label: "新建/导入", isBool: true },
    { act: "update", label: "编辑", isBool: true }, { act: "invalidate", label: "标无效", isBool: true }, { act: "convert", label: "转化", isBool: true }] },
  { mod: "customers", label: "客户", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "新建" }, { act: "update", label: "编辑" },
    { act: "transfer", label: "转移" }] },
  { mod: "contacts", label: "联系人", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "新建" }, { act: "update", label: "编辑" }, { act: "delete", label: "删除" }] },
  { mod: "activities", label: "跟进", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "记跟进" }, { act: "update", label: "编辑" },
    { act: "delete", label: "删除" }, { act: "to_business", label: "转商机" }] },
  { mod: "opportunities", label: "商机", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "新建" }, { act: "update", label: "编辑" }, { act: "to_order", label: "转订单" }] },
  { mod: "orders", label: "订单", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "新建" }, { act: "update", label: "编辑" },
    { act: "to_delivery", label: "转交付" }, { act: "upload_contract", label: "上传合同" }, { act: "mark_paid", label: "标记支付" }] },
  { mod: "products", label: "产品库", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "新建" }, { act: "update", label: "编辑" }] },
  { mod: "deliveries", label: "交付", actions: [
    { act: "read", label: "查看", isRead: true }, { act: "create", label: "新建" }, { act: "update", label: "编辑" },
    { act: "advance", label: "推进阶段" }] },
  // R16：团队关系（纯开关）。带团队=可邀请成员/审批离队；可入队=可被邀请/申请离队
  { mod: "team", label: "团队", actions: [
    { act: "lead", label: "带团队（邀请成员/审批离队）", isBool: true },
    { act: "join", label: "可入队（接受邀请/申请离队）", isBool: true }] },
  { mod: "users", label: "用户管理", actions: [{ act: "manage", label: "管理" }] },
  { mod: "permissions", label: "权限配置", actions: [{ act: "manage", label: "管理" }] },
  { mod: "dicts", label: "字典", actions: [{ act: "manage", label: "管理" }] },
  { mod: "numbering", label: "编号规则", actions: [{ act: "manage", label: "管理" }] },
  { mod: "automation", label: "自动化", actions: [{ act: "manage", label: "管理" }] },
  { mod: "audit", label: "审计日志", actions: [{ act: "read", label: "查看" }] },
  { mod: "dashboard", label: "仪表盘", actions: [{ act: "read", label: "查看" }] },
];

const FIELD_TABLE_LABELS: Record<string, string> = {
  customers: "客户", contacts: "联系人", activities: "跟进", opportunities: "商机",
  orders: "订单", products: "产品库", deliveries: "交付",
};

export interface FieldAclConfig {
  tab: "actions" | "fields";
  onTab: (t: "actions" | "fields") => void;
  defs: Record<string, { field: string; label: string }[]>;
  acls: Record<string, string>;
  onSetField: (key: string, v: string) => void;
}

export interface ScopeUserConfig {
  /** 已选成员：键为 perm_key（如 customers.read），值为用户 id 列表 */
  users: Record<string, number[]>;
  onSet: (permKey: string, ids: number[]) => void;
  targetUserId?: number;
  userList: { id: number; name: string; username: string }[];
}

export interface PermMatrixProps {
  perms: Record<string, string> | null;
  onChange: (key: string, v: string) => void;
  /** 该模块动作全关时下拉显示什么（范围本就不生效，仅避免空白） */
  defaultScope?: string;
  readOnly?: boolean;
  /** 角色模板不支持「指定成员」（名单是按人存的），角色配置传 false */
  allowCustom?: boolean;
  fields?: FieldAclConfig;
  scopeUsers?: ScopeUserConfig;
}

export function PermMatrix(props: PermMatrixProps) {
  const d = props.perms;
  const readOnly = props.readOnly === true;
  const allowCustom = props.allowCustom !== false;
  const defaultScope = props.defaultScope || "self";
  // 分组范围的选择意图：该组动作全关时也要记住，等开动作时按它落库
  const [scopeDraft, setScopeDraft] = useState<Record<string, string>>({});

  /** 某组当前的生效范围：优先看「查看」，其次任一已开启动作，全关则取默认。 */
  const moduleScope = (g: PermGroup): string => {
    if (scopeDraft[g.mod]) return scopeDraft[g.mod];
    const readV = d?.[`${g.mod}.read`];
    if (readV && readV !== "none") return readV;
    for (const a of g.actions) {
      const v = d?.[`${g.mod}.${a.act}`];
      if (v && v !== "none") return v;
    }
    return defaultScope;
  };

  /** 改某组生效范围：只改已开启的动作，关闭的保持关闭（避免一改范围把全组点亮）。 */
  const applyModuleScope = (g: PermGroup, scope: string) => {
    if (readOnly) return;
    setScopeDraft((x) => ({ ...x, [g.mod]: scope }));
    if (!d) return;
    for (const a of g.actions) {
      const k = `${g.mod}.${a.act}`;
      const v = d[k];
      if (v && v !== "none") props.onChange(k, scope);
    }
  };

  /** 下拉选项：历史数据里的「本人+协同」不在四档中，但保留显示，避免保存后值丢失。 */
  const scopeOptions = (cur: string) => {
    const choices = allowCustom ? SCOPE_CHOICES : SCOPE_CHOICES.filter((s) => s !== "custom");
    return choices.includes(cur)
      ? choices.map((s) => ({ value: s, label: SCOPE_LABELS[s] }))
      : [{ value: cur, label: SCOPE_LABELS[cur] || cur }, ...choices.map((s) => ({ value: s, label: SCOPE_LABELS[s] }))];
  };

  const fields = props.fields;
  const actionsPanel = (
    <div style={fields ? { maxHeight: 480, overflow: "auto", display: "flex", flexDirection: "column", gap: 10 } : { display: "flex", flexDirection: "column", gap: 10 }}>
      {PERM_MODULES.map((g) => {
        const cur = moduleScope(g);
        const isScoped = SCOPE_MODULES.has(g.mod);
        return (
          <div key={g.mod} data-mod={g.mod} style={{ border: "1px solid #f0f0f0", borderRadius: 8, padding: "8px 12px" }}>
            <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
              <Typography.Text strong style={{ fontSize: 13 }}>{g.label}</Typography.Text>
              {isScoped && (
                <div style={{ display: "flex", alignItems: "center", gap: 6, flex: "1 1 auto", justifyContent: "flex-end", minWidth: 0 }}>
                  <Typography.Text type="secondary" style={{ fontSize: 12, whiteSpace: "nowrap" }}>生效范围</Typography.Text>
                  <Select
                    size="small" style={{ minWidth: 112 }}
                    value={cur}
                    disabled={readOnly}
                    onChange={(x) => applyModuleScope(g, x)}
                    options={scopeOptions(cur)}
                  />
                  {cur === "custom" && props.scopeUsers && (
                    <Select
                      mode="multiple" size="small"
                      style={{ width: 240, flex: "0 1 240px", minWidth: 0 }}
                      placeholder="选择成员"
                      maxTagCount="responsive"
                      disabled={readOnly}
                      value={(props.scopeUsers.users[`${g.mod}.read`] || props.scopeUsers.users[`${g.mod}.update`] || [])
                        .filter((id) => id !== props.scopeUsers?.targetUserId)}
                      onChange={(ids: number[]) => {
                        const clean = ids.filter((id) => id !== props.scopeUsers?.targetUserId);
                        // 后端 target_ids 按用户全局存一份，同组所有 custom 动作共用这份名单
                        props.scopeUsers?.onSet(`${g.mod}.read`, clean);
                        for (const a of g.actions) {
                          const k = `${g.mod}.${a.act}`;
                          if (d?.[k] === "custom") props.scopeUsers?.onSet(k, clean);
                        }
                      }}
                      // 选中标签只显示姓名（省宽度），下拉列表仍带账号便于区分同名
                      options={(props.scopeUsers.userList || [])
                        .filter((u) => u.id !== props.scopeUsers?.targetUserId)
                        .map((u) => ({ value: u.id, label: u.name, title: u.username }))}
                      optionRender={(o) => `${o.data.label}（${o.data.title}）`}
                    />
                  )}
                </div>
              )}
            </div>
            <div style={{ display: "flex", flexWrap: "wrap", gap: 10, marginTop: 6 }}>
              {g.actions.map((a) => {
                const key = `${g.mod}.${a.act}`;
                const v = d?.[key] ?? "none";
                const on = v !== "none";
                // 开启动作时继承本组生效范围；无归属概念的模块（线索池/产品库/管理类）只写开
                return (
                  <Button
                    key={key} size="small"
                    type={on ? "primary" : "default"}
                    ghost={on}
                    disabled={readOnly}
                    onClick={() => props.onChange(key, on ? "none" : isScoped ? moduleScope(g) : "all")}
                  >
                    {a.label}{on ? " ✓" : ""}
                  </Button>
                );
              })}
            </div>
          </div>
        );
      })}
    </div>
  );

  if (!fields) return actionsPanel;

  return (
    <>
      <Tabs
        size="small" activeKey={fields.tab} onChange={(k) => fields.onTab(k as "actions" | "fields")}
        items={[
          { key: "actions", label: "操作与数据范围" },
          { key: "fields", label: "字段权限" },
        ]}
      />
      <div style={{ marginBottom: 8 }}>
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          {fields.tab === "actions"
            ? "每组「生效范围」作用于该组全部操作（查看 / 新建 / 编辑 / 转移 / 记跟进 等）：仅本人 / 团队（本人 + 分管销售）/ 指定成员 / 全部；动作按钮只决定能不能做，开启时自动按本组范围执行。保存后即时生效。"
            : "字段级权限：可编辑 / 只读可见 / 脱敏（138****5678、***）/ 隐藏（后端不返回，F12 也看不到）。"}
        </Typography.Text>
      </div>
      {fields.tab === "fields" ? (
        <div style={{ maxHeight: 480, overflow: "auto", display: "flex", flexDirection: "column", gap: 10 }}>
          {Object.entries(fields.defs).map(([tname, cols]) => (
            <div key={tname} style={{ border: "1px solid #f0f0f0", borderRadius: 8, padding: "8px 12px" }}>
              <Typography.Text strong style={{ fontSize: 13 }}>
                {FIELD_TABLE_LABELS[tname] || tname}
              </Typography.Text>
              <div style={{ display: "flex", flexWrap: "wrap", gap: 10, marginTop: 6 }}>
                {cols.map((c) => {
                  const key = `${tname}.${c.field}`;
                  const mode = fields.acls[key] || "edit";
                  return (
                    <Select
                      key={key} size="small" style={{ minWidth: 140 }}
                      value={mode}
                      disabled={readOnly}
                      onChange={(v) => fields.onSetField(key, v)}
                      options={[
                        { value: "edit", label: `${c.label}·可编辑` },
                        { value: "readonly", label: `${c.label}·只读` },
                        { value: "mask", label: `${c.label}·脱敏` },
                        { value: "hide", label: `${c.label}·隐藏` },
                      ]}
                    />
                  );
                })}
              </div>
            </div>
          ))}
          {Object.keys(fields.defs).length === 0 && (
            <Typography.Text type="secondary">无可配置字段</Typography.Text>
          )}
        </div>
      ) : actionsPanel}
    </>
  );
}
