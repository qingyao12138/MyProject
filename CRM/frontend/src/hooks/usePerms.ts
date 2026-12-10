/** R13 权限 hook：从登录态读全量权限点（/auth/me 下发），供按钮/菜单渲染。
 * perms 形如 {"customers.read": "all", "customers.update": "none", ...}
 * hasPerm("customers.update") → boolean；scopeOf("customers.read") → none/self/collab/custom/all；
 * canRow("customers.update", r.owner_id) → 行级写权限（与后端 check_write_scope 同口径：
 * all 或无归属人放行；self/collab/custom 仅本人记录）。
 * 未登录或权限缺失时回退按角色推断（与后端 ROLE_TEMPLATES 同口径）。 */

import { useMemo } from "react";

export function parsePerms(raw: unknown): Record<string, string> {
  return raw && typeof raw === "object" ? (raw as Record<string, string>) : {};
}

/** 与后端 perm_defs._tpl_* 同口径的角色回退（crm_user.permissions 缺失时的兜底）。 */
const MANAGER_TEAM_MODULES = ["customers", "contacts", "activities", "opportunities", "orders", "deliveries"];

const FALLBACK_BY_ROLE: Record<string, (key: string) => string> = {
  // R16：管理员可带团队，但不作为成员被邀请
  admin: (k) => (k === "team.join" ? "none" : "all"),
  manager: (k) => {
    const [mod, act] = k.split(".");
    if (["users", "permissions", "dicts", "numbering", "automation"].includes(mod)) return "none";
    // R14：产品库对主管只读（价格与上下架由运营维护）
    if (mod === "products") return act === "read" ? "all" : "none";
    // R16：主管默认带团队、不作为成员被邀请
    if (mod === "team") return act === "lead" ? "all" : "none";
    // R14：主管业务数据默认「团队成员」（自己 + 分管销售），非全公司
    if (MANAGER_TEAM_MODULES.includes(mod)) return act === "create" ? "all" : "team";
    return "all";
  },
  sales: (k) => {
    const [mod, act] = k.split(".");
    if (["users", "permissions", "dicts", "numbering", "automation", "audit", "dashboard"].includes(mod)) return "none";
    if (mod === "leads") {
      // R14 线索池=总开关；销售默认不开 新建/导入 与 编辑
      const m: Record<string, string> = { read: "all", create: "none", import: "none", update: "none", invalidate: "all", convert: "all" };
      return m[act] ?? "none";
    }
    if (mod === "products") return act === "read" ? "all" : "none";
    if (mod === "orders") {
      // R14 定稿：销售管自己的订单（仅本人可见可编辑，可新建/标支付/传合同/转交付）
      const m: Record<string, string> = { read: "self", create: "all", update: "self", upload_contract: "self", to_delivery: "self", mark_paid: "self" };
      return m[act] ?? "none";
    }
    if (mod === "deliveries") return act === "read" ? "collab" : "none";
    // R16：销售默认可入队、不能带团队
    if (mod === "team") return act === "join" ? "all" : "none";
    if (act === "read") return "self";
    if (act === "create") return "all";
    if (["update", "to_business", "to_order"].includes(act)) return "self";
    return "none"; // delete / transfer
  },
  ops: (k) => {
    const [mod, act] = k.split(".");
    if (mod === "deliveries" || mod === "products") return "all";
    if (["customers", "contacts", "orders", "activities", "dashboard"].includes(mod)) return act === "read" ? "all" : "none";
    return "none";
  },
};

/** 团队成员 id（登录态 crm_user.team_members 下发，用于 team 范围的行级判断）。 */
function readTeamIds(): number[] {
  try {
    const u = JSON.parse(localStorage.getItem("crm_user") || "{}") as { team_members?: { id: number }[] };
    return (u.team_members || []).map((m) => m.id);
  } catch {
    return [];
  }
}

/** 指定成员范围里的成员 id（登录态 crm_user.scope_target_ids 下发）。 */
function readScopeTargetIds(): number[] {
  try {
    const u = JSON.parse(localStorage.getItem("crm_user") || "{}") as { scope_target_ids?: number[] };
    return u.scope_target_ids || [];
  } catch {
    return [];
  }
}

export function usePerms(permsRaw: unknown, role?: string, userId?: number) {
  return useMemo(() => {
    const perms = parsePerms(permsRaw);
    const teamIds = readTeamIds();
    const scopeTargetIds = readScopeTargetIds();
    const get = (key: string): string => {
      if (key in perms) return perms[key];
      const fb = FALLBACK_BY_ROLE[role || "sales"];
      return fb ? fb(key) : "none";
    };
    return {
      hasPerm: (key: string) => get(key) !== "none",
      scopeOf: (key: string) => get(key),
      canRow: (key: string, ownerId: number | null | undefined) => {
        const [mod] = key.split(".");
        const actScope = get(key);
        if (actScope === "none") return false;
        // R14：生效范围是「模块级」——该组所有操作共用「查看」的范围，
        // 动作权限点只表示开/关。否则会出现「客户已设全部、编辑/记跟进仍按仅本人」。
        const readScope = get(`${mod}.read`);
        const s = readScope && readScope !== "none" ? readScope : actScope;
        if (s === "all" || ownerId == null) return true;
        // R14：team = 本人 + 分管销售；custom = 本人 + 管理员勾选的成员
        if (s === "team") return ownerId === userId || teamIds.includes(ownerId);
        if (s === "custom") return ownerId === userId || scopeTargetIds.includes(ownerId);
        return ownerId === userId;
      },
      canWrite: (module: string) => get(`${module}.create`) !== "none" || get(`${module}.update`) !== "none",
    };
  }, [permsRaw, role, userId]);
}
