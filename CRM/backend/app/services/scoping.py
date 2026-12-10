"""数据权限集中地（02 §5 / 06 §3.3；R13 升级为动态权限引擎驱动）。

- scoped_query：按账号权限点的 read scope 过滤（none/self/collab/all）；
- ensure_can_write：按"模块.动作"权限点判定（action=create/update/delete/特殊）。
无个人配置时走角色模板 = 原四角色硬编码行为，完全兼容。
"""

from sqlalchemy import String, cast, or_
from sqlalchemy.orm import Query, Session

from app.core.errors import ForbiddenError
from app.models.customer import CrmContact, CrmCustomer
from app.models.lead import CrmLead
from app.models.opportunity import CrmActivity, CrmOpportunity
from app.models.order import CrmDelivery, CrmOrder
from app.models.product import CrmProduct
from app.models.sys import SysUser

# 角色常量（保留供外部引用）
ROLE_ADMIN = "admin"
ROLE_MANAGER = "manager"
ROLE_SALES = "sales"
ROLE_OPS = "ops"

ALL_DATA_ROLES = {ROLE_ADMIN, ROLE_MANAGER}

# 模型 → 权限模块名
_MODEL_MODULE = {
    CrmCustomer: "customers", CrmContact: "contacts", CrmActivity: "activities",
    CrmOpportunity: "opportunities", CrmOrder: "orders", CrmDelivery: "deliveries",
    CrmProduct: "products", CrmLead: "leads",
}


def is_all_data(user: SysUser) -> bool:

    return user.role in ALL_DATA_ROLES  # 兼容旧引用；真实范围以 scoped_query 为准


def _collab_match(column, user_id: int):
    """JSON 数组 [uid,...] 精确包含 user_id（兼容 MySQL 紧凑 / SQLite 带空格两种序列化）。"""
    s = cast(column, String)
    return or_(
        s.like(f"%[{user_id}]%"),
        s.like(f"%[{user_id},%"), s.like(f"%[{user_id}, %"),
        s.like(f"%,{user_id}]%"), s.like(f"%, {user_id}]%"),
        s.like(f"%,{user_id},%"), s.like(f"%, {user_id},%"),
    )


def team_user_ids(db: Session, user: SysUser) -> list[int]:
    """团队成员 = 本人 + 直接下属（manager_id 指向本人且在职）。

    R14：主管默认范围由此支撑——scoped_query（读）与 check_write_scope（写）共用同一份口径。
    """
    ids = [user.id]
    subs = db.query(SysUser.id).filter(SysUser.manager_id == user.id, SysUser.is_active.is_(True)).all()
    ids.extend(sid for (sid,) in subs)
    return ids


def scoped_query(db: Session, user: SysUser, model) -> Query:
    """构造带数据权限过滤的基础查询。任何列表/详情查询必须经它。

    R13：read scope 来自权限点（模板=旧行为）——
    all=全量；self=owner=me；collab=owner=me OR 协同含 me（orders/deliveries）；
    none=整表不可见（403，与旧 ops-leads/ops-opps 行为一致）。
    线索池特例保留：read 权限的账号看到的池不含 converted（admin 除外）。
    """
    module = _MODEL_MODULE.get(model)
    q = db.query(model)

    from app.services import perms as _p

    p = _p.load_user_perms(db, user)

    if module is None:
        # 非业务表（审计/字典等）默认全量，管理入口由各 API 自行把关
        return q

    scope = _p.read_scope(p, module)

    # R13 主管自助切换：scope_preference 只能在权限点范围内收窄，不能放大
    # （R14：模板改为 team 后，「仅自己」仍可把 all/team 收窄；「团队」可把 all 收窄）
    pref = user.scope_preference
    if pref == "self" and scope in ("all", "team"):
        scope = "self"
    elif pref == "team" and scope == "all":
        scope = "team"

    if scope == "none":
        raise ForbiddenError(f"当前账号无权查看{ {'customers':'客户','contacts':'联系人','activities':'跟进','opportunities':'商机','orders':'订单','products':'产品','deliveries':'交付','leads':'线索池'}.get(module, module)}数据（管理员已关闭）")

    # 联系人自身没有 owner 列：可见范围一律按所属客户（主归属）的 owner 判定，
    # 不能因为模型缺少 owner_id 就回退成全量（否则 custom/team 会看到全部联系人）。
    if model is CrmContact:
        if scope == "all":
            return q
        qc = q.join(CrmCustomer, CrmContact.customer_id == CrmCustomer.id)
        if scope == "custom":
            from app.models.sys import SysUserScopeUser

            target_ids = [tid for (tid,) in db.query(SysUserScopeUser.target_user_id).filter(SysUserScopeUser.user_id == user.id).all()]
            return qc.filter(CrmCustomer.owner_id.in_(list({user.id, *target_ids})))
        if scope == "team":
            return qc.filter(CrmCustomer.owner_id.in_(team_user_ids(db, user)))
        # self / collab：联系人无协同概念，按所属客户 owner 归本人
        return qc.filter(CrmCustomer.owner_id == user.id)

    if scope == "all":
        if model is CrmLead:
            # 线索池（R14 定稿）：查看=总开关——开着即可见全池（含无效线索）；
            # 已转化仍仅管理员 + 转化人可见（转化即归属语义）
            if user.role != ROLE_ADMIN:
                return q.filter(or_(CrmLead.status != "converted", CrmLead.owner_id == user.id))
        return q

    if scope == "custom":
        # R13 指定人员：自己 + 管理员勾选的特定人员（不限个数）
        from app.models.sys import SysUserScopeUser

        target_ids = [tid for (tid,) in db.query(SysUserScopeUser.target_user_id).filter(SysUserScopeUser.user_id == user.id).all()]
        visible_ids = list({user.id, *target_ids})  # 去重，含自己
        owner_col2 = model.owner_id if hasattr(model, "owner_id") else None
        if owner_col2 is not None:
            return q.filter(owner_col2.in_(visible_ids))
        return q

    if scope == "team":
        # R13/R14 团队范围：自己 + 分管销售的 数据（含协同）
        team_ids = team_user_ids(db, user)
        owner_col = model.owner_id if hasattr(model, "owner_id") else None
        if owner_col is not None:
            if hasattr(model, "collaborators"):
                return q.filter(or_(owner_col.in_(team_ids), _collab_match(model.collaborators, user.id)))
            return q.filter(owner_col.in_(team_ids))
        return q

    # self / collab
    if model is CrmLead:
        # 线索池（R14 定稿）：查看与范围无关——开着即可见全池（含无效）；已转化仅管理员+转化人
        if user.role != ROLE_ADMIN:
            return q.filter(or_(CrmLead.status != "converted", CrmLead.owner_id == user.id))
        return q
    if model is CrmProduct:
        return q  # 产品 read=self/collab 无业务意义，回退全量（模板里销售产品只读全量）
    owner_col = model.owner_id
    if scope == "collab" and hasattr(model, "collaborators"):
        return q.filter(or_(owner_col == user.id, _collab_match(model.collaborators, user.id)))
    return q.filter(owner_col == user.id)


# 写动作 → 权限动作名 的映射（service 调用点传的 action 之外的别名）
_ACTION_ALIASES = {
    "transfer": "transfer", "to_business": "to_business", "to_order": "to_order",
    "to_delivery": "to_delivery", "upload_contract": "upload_contract", "mark_paid": "mark_paid",
    "import": "import",  # leads 的 import 跟 create 同权限（单独处理见下 "invalidate": "invalidate", "convert": "convert", "advance": "advance",
}

# 各模块允许的特殊动作（校验拼 key 时防错拼）
_MODULE_ACTIONS = {
    "customers": {"read", "create", "update", "delete", "transfer"},
    "contacts": {"read", "create", "update", "delete"},
    "activities": {"read", "create", "update", "delete", "to_business"},
    "opportunities": {"read", "create", "update", "delete", "to_order"},
    "orders": {"read", "create", "update", "delete", "to_delivery", "upload_contract", "mark_paid"},
    "products": {"read", "create", "update", "delete", "import"},
    "deliveries": {"read", "create", "update", "delete", "advance"},
    "leads": {"read", "create", "import", "update", "invalidate", "convert"},
}


def ensure_can_write(user: SysUser, module: str, action: str = "create", db: Session | None = None) -> None:
    """写权限校验（R13：按"模块.动作"权限点；默认 action=create 兼容旧调用）。

    注意：需要 db 会话加载个人权限。旧调用（无 db）走惰性 SessionLocal。
    """
    from app.db.session import SessionLocal
    from app.services import perms as _p

    act = _ACTION_ALIASES.get(action, action)
    if module == "leads" and act == "import":
        act = "create"  # R13: 线索导入跟新建同权限
    if act not in _MODULE_ACTIONS.get(module, {act}):
        act = action  # 未知动作原样拼（防御）
    sess = db if db is not None else SessionLocal()
    try:
        p = _p.load_user_perms(sess, user)
        _p.ensure_action(p, module, act)
    finally:
        if db is None:
            sess.close()
