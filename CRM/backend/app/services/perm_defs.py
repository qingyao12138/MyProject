"""R13 权限点定义与角色模板（动态 RBAC 一期）。

权限点 = "模块.动作"，值 scope ∈ none / self / collab / all：
- 读动作（read）：scope 表示数据范围（none=整表不可见；self=仅本人；collab=本人+协同；all=全部）
- 写动作（create/update/delete/特殊）：scope=none/off 或 on（内部用 all 表示开）
角色模板翻译自 scoping.py 现有硬编码——无个人配置时行为与现状完全一致。
"""

# 模块 → 动作清单（UI 树形分组用；label 为界面文案）
PERM_TREE: dict[str, list[tuple[str, str]]] = {
    "customers": [
        ("read", "查看"), ("create", "新建"), ("update", "编辑"), ("transfer", "转移"),
    ],
    "contacts": [("read", "查看"), ("create", "新建"), ("update", "编辑"), ("delete", "删除")],
    "activities": [
        ("read", "查看"), ("create", "记跟进"), ("update", "编辑"), ("delete", "删除"), ("to_business", "转商机"),
    ],
    "opportunities": [
        ("read", "查看"), ("create", "新建"), ("update", "编辑"), ("to_order", "转订单"),
    ],
    "orders": [
        ("read", "查看"), ("create", "新建"), ("update", "编辑"),
        ("to_delivery", "转交付"), ("upload_contract", "上传合同"), ("mark_paid", "标记支付"),
    ],
    "products": [("read", "查看"), ("create", "新建"), ("update", "编辑")],
    "deliveries": [("read", "查看"), ("create", "新建"), ("update", "编辑"), ("advance", "推进阶段")],
    # R16 团队（纯开关，无数据范围）：lead=当主管带人（邀请/审批离队），join=可入队（接受邀请/申请离队）
    "team": [("lead", "带团队"), ("join", "可入队")],
    # R14 定稿：线索池查看=总开关（开=全池可见含无效，关=不可见），无范围/无效之分
    "leads": [("read", "查看"), ("create", "新建/导入"), ("import", "导入(跟create)"), ("update", "编辑"), ("invalidate", "标无效"), ("convert", "转化")],
    # 管理类（scope 只有 none/all）
    "users": [("manage", "用户管理")],
    "permissions": [("manage", "权限配置")],
    "dicts": [("manage", "字典")],
    "numbering": [("manage", "编号规则")],
    "automation": [("manage", "自动化")],
    "audit": [("read", "审计日志")],
    "dashboard": [("read", "仪表盘")],
}

MODULE_LABELS = {
    "customers": "客户", "contacts": "联系人", "activities": "跟进", "opportunities": "商机",
    "orders": "订单", "products": "产品库", "deliveries": "交付", "leads": "线索池", "team": "团队",
    "users": "用户管理", "permissions": "权限配置", "dicts": "字典", "numbering": "编号规则",
    "automation": "自动化", "audit": "审计日志", "dashboard": "仪表盘",
}

# 读范围可选档位（写动作固定 off/on）
READ_SCOPES = ["none", "self", "team", "collab", "custom", "all"]
READ_SCOPE_LABELS = {"none": "不可见", "self": "仅本人", "team": "团队成员", "collab": "本人+协同",
                     "custom": "指定人员", "all": "全部"}

# R14：主管默认「团队成员」的模块（读=看团队，写=改团队）
MANAGER_TEAM_MODULES = {"customers", "contacts", "activities", "opportunities", "orders", "deliveries"}


# ---- 四角色模板（翻译 scoping.py 现状）----
def _tpl_admin() -> dict[str, dict[str, str]]:
    t = {}
    for mod, actions in PERM_TREE.items():
        t[mod] = {a: "all" for a, _ in actions}
    # R16：管理员可带团队，但不作为成员被邀请（避免超管出现在别人的候选名单里）
    t["team"]["join"] = "none"
    return t


def _tpl_manager() -> dict[str, dict[str, str]]:
    """主管（R14 定稿）：业务数据默认「团队成员」——只能看/改自己 + 分管销售的数据，
    不再是全公司；线索池公共池、仪表盘、审计仍全量；产品库只读（改价/上下架归运营）；
    管理类无。

    管理员若需要某位主管看全公司，在权限配置里把对应模块的「查看」改成「全部」即可。
    """
    t = {}
    for mod, actions in PERM_TREE.items():
        if mod in ("users", "permissions", "dicts", "numbering", "automation"):
            t[mod] = {a: "none" for a, _ in actions}
        elif mod == "products":
            # R14：产品库对主管只读——新建/编辑默认关闭（价格与上下架由运营维护）
            t[mod] = {"read": "all", **{a: "none" for a, _ in actions if a != "read"}}
        elif mod == "team":
            # R16：主管默认能带人，但不作为成员被邀请（与 R14 硬编码口径一致）
            t[mod] = {a: ("all" if a == "lead" else "none") for a, _ in actions}
        elif mod in MANAGER_TEAM_MODULES:
            # 读=团队成员；新建不限（建了就是自己的）；其余写动作=团队成员
            t[mod] = {
                a: ("team" if a == "read" else "all" if a == "create" else "team")
                for a, _ in actions
            }
        else:
            t[mod] = {a: "all" for a, _ in actions}
    return t


def _tpl_sales() -> dict[str, dict[str, str]]:
    """销售（R14 重规划）：默认能干完自己的日常管线——
    线索录入/编辑/转化 → 名下客户/联系人/跟进/商机的增改 → 赢单转订单、补传合同；
    删除与客户转移默认关（交主管），标支付/交付推进不参与（交主管/运营），动不了别人的数据。"""
    t = {}
    for mod, actions in PERM_TREE.items():
        if mod in ("users", "permissions", "dicts", "numbering", "automation", "audit", "dashboard"):
            t[mod] = {a: "none" for a, _ in actions}
        elif mod == "leads":
            # 线索池公共（R14 定稿）：动作开启即全池可用；销售默认不开 新建/导入 与 编辑
            t[mod] = {"read": "all", "create": "none", "import": "none", "update": "none",
                      "invalidate": "all", "convert": "all"}
        elif mod == "products":
            t[mod] = {"read": "all", **{a: "none" for a, _ in actions if a != "read"}}  # 产品目录只读
        elif mod == "orders":
            # R14 定稿：销售管自己的订单——仅本人可见可编辑，可新建/标支付/传合同/转交付
            t[mod] = {"read": "self", "create": "all", "update": "self", "upload_contract": "self",
                      "to_delivery": "self", "mark_paid": "self"}
        elif mod == "deliveries":
            t[mod] = {"read": "collab", **{a: "none" for a, _ in actions if a != "read"}}
        elif mod == "team":
            # R16：销售默认可入队（接受邀请/申请离队），不能带团队
            t[mod] = {a: ("all" if a == "join" else "none") for a, _ in actions}
        else:
            # 客户/联系人/跟进/商机：读+改仅本人，新建不限（新建即归属自己），转商机/转订单仅本人
            t[mod] = {"read": "self", "create": "all", "update": "self", "delete": "none",
                      **{a: "self" for a, _ in actions if a in ("to_business", "to_order")}}
    t["customers"]["transfer"] = "none"  # 客户转移交主管处理
    return t


def _tpl_ops() -> dict[str, dict[str, str]]:
    """运营：交付/产品全量读写；客户/联系人/订单/跟进/商机只读全量；线索/商机不可见（现 403）；管理类无。"""
    t = {}
    for mod, actions in PERM_TREE.items():
        if mod in ("deliveries", "products"):
            t[mod] = {a: "all" for a, _ in actions}
        elif mod in ("customers", "contacts", "orders", "activities"):
            t[mod] = {"read": "all", **{a: "none" for a, _ in actions if a != "read"}}
        elif mod == "dashboard":
            t[mod] = {"read": "all"}
        else:
            t[mod] = {a: "none" for a, _ in actions}
    return t


ROLE_TEMPLATES = {
    "admin": _tpl_admin,
    "manager": _tpl_manager,
    "sales": _tpl_sales,
    "ops": _tpl_ops,
}


def default_perms(role: str) -> dict[str, dict[str, str]]:
    return ROLE_TEMPLATES.get(role, ROLE_TEMPLATES["sales"])()


def flatten_template(role: str) -> dict[str, str]:
    """R15：把内置角色模板拍平成 {"customers.read": "all"}。

    只输出 PERM_TREE 中真实存在的动作（与前端权限树一致）；**未知角色返回空字典**
    ——自定义角色的缺失键必须回退 none，不能像 default_perms 那样回退销售模板。
    本函数只服务于内置角色，以及迁移/种子的快照生成。
    """
    fn = ROLE_TEMPLATES.get(role)
    if fn is None:
        return {}
    flat: dict[str, str] = {}
    for mod, actions in fn().items():
        tree_acts = {a for a, _ in PERM_TREE.get(mod, [])}
        for act, scope in actions.items():
            if act in tree_acts:
                flat[f"{mod}.{act}"] = scope
    return flat


# R15 内置角色元数据（迁移与 seeds 的初始化依据；入库后代码不再覆盖其权限矩阵）
BUILTIN_ROLES: list[dict] = [
    {"code": "admin", "name": "管理员", "description": "系统管理员，全部权限，不可修改", "is_locked": True, "sort": 0},
    {"code": "manager", "name": "主管", "description": "销售主管，管理团队成员与业务数据", "is_locked": False, "sort": 1},
    {"code": "sales", "name": "销售", "description": "销售人员，负责自己名下的客户与商机", "is_locked": False, "sort": 2},
    {"code": "ops", "name": "运营", "description": "运营人员，负责交付与产品库", "is_locked": False, "sort": 3},
]
