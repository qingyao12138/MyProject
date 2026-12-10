"""认证与用户端点（03 §3.1）。"""

from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, require_permission
from app.db.session import get_db
from app.models.sys import SysRole, SysUser, SysUserFieldAcl, SysUserPermission
from app.schemas.auth import (
    LoginRequest,
    PasswordChange,
    RefreshRequest,
    TokenPair,
    UserCreate,
    UserOut,
    UserUpdate,
)
from app.schemas.common import OkResponse
from app.services import auth_service

router = APIRouter(tags=["auth"])

_manage_users = require_permission("users.manage", "管理用户")
_manage_perms = require_permission("permissions.manage", "配置权限")


def _users_out(db: Session, rows: list[SysUser]) -> list[UserOut]:
    """批量补角色显示名（R15）与「带团队」标记（R16），避免逐行查角色矩阵。"""
    from app.services.perms import load_role_flat

    role_names = {r.code: r.name for r in db.query(SysRole).all()}
    role_flat: dict[str, dict[str, str]] = {}
    overrides: dict[int, dict[str, str]] = {}
    if rows:
        for row in (
            db.query(SysUserPermission)
            .filter(SysUserPermission.user_id.in_([u.id for u in rows]))
            .all()
        ):
            overrides.setdefault(row.user_id, {})[row.perm_key] = row.scope
    out: list[UserOut] = []
    for u in rows:
        item = UserOut.model_validate(u)
        item.role_name = role_names.get(u.role, u.role)
        flat = role_flat.get(u.role)
        if flat is None:
            flat = role_flat[u.role] = load_role_flat(db, u.role)
        merged = {**flat, **overrides.get(u.id, {})}
        item.can_lead = merged.get("team.lead", "none") != "none"
        out.append(item)
    return out


def _user_out(db: Session, u: SysUser) -> UserOut:
    """单个用户的输出（建号/改号接口用）。"""
    return _users_out(db, [u])[0]


@router.post("/auth/login", response_model=TokenPair)
def login(data: LoginRequest, db: Session = Depends(get_db)):
    return auth_service.login(db, data)


@router.post("/auth/refresh", response_model=TokenPair)
def refresh(data: RefreshRequest, db: Session = Depends(get_db)):
    return auth_service.refresh(db, data.refresh_token)


@router.get("/auth/me")
def me(user: SysUser = Depends(get_current_user), db: Session = Depends(get_db)):
    """R13：附带全量权限点（前端按钮/菜单渲染依据；格式 {"customers.read": "all", ...}）。"""
    from app.services.perms import load_user_perms

    base = UserOut.model_validate(user).model_dump(mode="json")
    base["permissions"] = load_user_perms(db, user)
    from app.services.field_acl import load_field_acls

    base["field_acls"] = [f"{t}.{f}:{m}" for (t, f), m in load_field_acls(db, user).items()]
    base["scope_preference"] = user.scope_preference
    base["manager_id"] = user.manager_id
    # R15：角色显示名与是否管理员（前端不再按 role 字符串判断菜单/按钮）
    role_row = db.query(SysRole).filter(SysRole.code == user.role).first()
    base["role_name"] = role_row.name if role_row else user.role
    base["is_admin"] = bool(role_row.is_locked) if role_row else user.role == "admin"
    base["role_active"] = role_row.is_active if role_row else True
    # 指定成员范围里的成员 id（前端行级按钮判断用，与 check_write_scope 的 custom 同口径）
    from app.models.sys import SysUserScopeUser

    base["scope_target_ids"] = [
        tid for (tid,) in db.query(SysUserScopeUser.target_user_id).filter(SysUserScopeUser.user_id == user.id).all()
    ]
    # 团队成员（有分管时返回）
    subs = db.query(SysUser).filter(SysUser.manager_id == user.id, SysUser.is_active.is_(True)).all()
    base["team_members"] = [{"id": s.id, "name": s.name, "username": s.username, "role": s.role} for s in subs]
    return base


@router.get("/auth/me/team")
def my_team(user: SysUser = Depends(get_current_user), db: Session = Depends(get_db)):
    """R13：我的团队成员（分管的销售列表）。"""
    subs = db.query(SysUser).filter(SysUser.manager_id == user.id, SysUser.is_active.is_(True)).all()
    return {"members": [{"id": s.id, "name": s.name, "username": s.username, "role": s.role} for s in subs]}


@router.put("/auth/me/scope")
def set_scope_preference(
    data: dict,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """主管自助切换数据范围：body={"scope": "self"/"team"/"all"}。

    - self：只看自己的数据
    - team：自己 + 分管销售的数据（R14 主管默认）
    - all：恢复角色默认
    仅对 read scope 为 all/team 的账号有效（主管/管理员）；销售本来就 self，切了也无意义。
    """
    from app.core.errors import BadRequestError, ForbiddenError
    from app.services.perms import load_user_perms

    new_scope = data.get("scope")
    if new_scope not in ("self", "team", "all", None):
        raise BadRequestError("scope 仅支持 self / team / all")
    # R14：主管模板已是 team，故 all/team 两种 read scope 都允许切（只能在权限点范围内收窄）
    p = load_user_perms(db, user)
    if p.get("customers.read") not in ("all", "team"):
        raise ForbiddenError("当前角色不支持切换数据范围")
    user.scope_preference = new_scope  # None = 恢复默认
    db.commit()
    return {"ok": True, "scope": new_scope}


@router.put("/auth/me/password", response_model=OkResponse)
def change_password(
    data: PasswordChange,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    auth_service.change_own_password(db, user, data.old_password, data.new_password)
    return OkResponse()


@router.get("/users", response_model=list[UserOut])
def list_users(
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """用户列表：有用户管理权 → 全量；主管（可转移客户）→ 仅可分配的销售。

    R15：不再按角色字符串判断——自定义角色被授予 users.manage 或 customers.transfer 即可读。
    """
    from app.core.errors import ForbiddenError
    from app.services.perms import can, load_user_perms

    p = load_user_perms(db, user)
    if not (can(p, "users.manage") or can(p, "customers.transfer")):
        raise ForbiddenError("需要主管/管理员权限")
    rows = auth_service.list_users(db, requester=user)
    return _users_out(db, rows)


@router.get("/users/options")
def user_options(
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """精简人员列表（仅 id/姓名/账号/角色），供「选择负责人」类下拉使用。

    R14：转移客户等动作可能授权给销售，但 /users 是用户管理接口（仅主管/管理员）。
    这里只暴露选择器必需的最小字段，登录即可读，避免授权后下拉取不到人。
    路由需声明在 /users/{user_id} 之前，否则 "options" 会被当成路径参数。
    """
    rows = db.query(SysUser).filter(SysUser.is_active.is_(True)).order_by(SysUser.id).all()
    names = {r.code: r.name for r in db.query(SysRole).all()}
    return [
        {
            "id": u.id, "name": u.name, "username": u.username, "role": u.role,
            "role_name": names.get(u.role), "is_active": True,
        }
        for u in rows
    ]


@router.post("/users", response_model=UserOut)
def create_user(
    data: UserCreate,
    operator: SysUser = Depends(_manage_users),
    db: Session = Depends(get_db),
):
    return _user_out(db, auth_service.create_user(operator, db, data))


@router.patch("/users/{user_id}", response_model=UserOut)
def update_user(
    user_id: int,
    data: UserUpdate,
    operator: SysUser = Depends(_manage_users),
    db: Session = Depends(get_db),
):
    return _user_out(db, auth_service.update_user(operator, db, user_id, data))


@router.get("/users/{user_id}/field-acls")
def get_user_field_acls(
    user_id: int,
    operator: SysUser = Depends(_manage_perms),
    db: Session = Depends(get_db),
):
    """R13 二期：读账号字段级 ACL（表×字段×模式）。"""
    from app.core.errors import NotFoundError
    from app.services.field_acl import FIELD_ACL_DEFS, load_field_acls

    target = db.query(SysUser).filter(SysUser.id == user_id).first()
    if not target:
        raise NotFoundError("用户不存在")
    acls = load_field_acls(db, target)
    return {
        "user_id": user_id,
        "defs": {t: [{"field": f, "label": lb, "type": tp} for f, lb, tp in cols] for t, cols in FIELD_ACL_DEFS.items()},
        "acls": {f"{t}.{f}": m for (t, f), m in acls.items()},
    }


@router.put("/users/{user_id}/field-acls")
def put_user_field_acls(
    user_id: int,
    data: dict,
    operator: SysUser = Depends(_manage_perms),
    db: Session = Depends(get_db),
):
    """R13 二期：保存字段级 ACL。body={"acls": {"contacts.phone": "mask", ...}}——
    edit 模式删除个人行（回默认可编辑）。"""
    from app.core.errors import BadRequestError, NotFoundError
    from app.services.field_acl import FIELD_MODES, VALID_FIELDS

    target = db.query(SysUser).filter(SysUser.id == user_id).first()
    if not target:
        raise NotFoundError("用户不存在")
    acls_in = data.get("acls")
    if not isinstance(acls_in, dict):
        raise BadRequestError("body 需要 {acls: {}}")
    for k, mode in acls_in.items():
        if "." not in k or mode not in FIELD_MODES:
            raise BadRequestError(f"非法字段配置：{k}={mode}")
        t, f = k.split(".", 1)
        if t not in VALID_FIELDS or f not in VALID_FIELDS[t]:
            raise BadRequestError(f"不可配置的字段：{k}")
    db.query(SysUserFieldAcl).filter(SysUserFieldAcl.user_id == user_id).delete()
    for k, mode in acls_in.items():
        if mode != "edit":
            t, f = k.split(".", 1)
            db.add(SysUserFieldAcl(user_id=user_id, table_name=t, field_name=f, mode=mode))
    db.commit()
    return {"ok": True}


@router.get("/users/{user_id}/scope-users")
def get_scope_users(
    user_id: int,
    operator: SysUser = Depends(_manage_perms),
    db: Session = Depends(get_db),
):
    """R13：读指定人员范围列表。"""
    from app.models.sys import SysUserScopeUser

    rows = db.query(SysUserScopeUser).filter(SysUserScopeUser.user_id == user_id).all()
    return {"user_id": user_id, "target_ids": [r.target_user_id for r in rows]}


@router.put("/users/{user_id}/scope-users")
def put_scope_users(
    user_id: int,
    data: dict,
    operator: SysUser = Depends(_manage_perms),
    db: Session = Depends(get_db),
):
    """R13：保存指定人员范围。body={"target_ids": [25, 26]}——该用户可看这些人+自己的数据。"""
    from app.core.errors import BadRequestError, NotFoundError
    from app.models.sys import SysUserScopeUser

    target = db.query(SysUser).filter(SysUser.id == user_id).first()
    if not target:
        raise NotFoundError("用户不存在")
    ids = data.get("target_ids", [])
    if not isinstance(ids, list):
        raise BadRequestError("body 需要 {target_ids: []}")
    for tid in ids:
        if not db.query(SysUser).filter(SysUser.id == tid).first():
            raise BadRequestError(f"用户 {tid} 不存在")
    db.query(SysUserScopeUser).filter(SysUserScopeUser.user_id == user_id).delete()
    for tid in set(ids):
        db.add(SysUserScopeUser(user_id=user_id, target_user_id=tid))
    db.commit()
    return {"ok": True}


@router.delete("/users/{user_id}")
def delete_user(
    user_id: int,
    operator: SysUser = Depends(_manage_users),
    db: Session = Depends(get_db),
):
    """删除账号（线上需求）：仅 admin；仅限名下无业务数据的账号。"""
    auth_service.delete_user(operator, db, user_id)
    return {"ok": True}


@router.get("/users/{user_id}/permissions")
def get_user_permissions(
    user_id: int,
    operator: SysUser = Depends(_manage_perms),
    db: Session = Depends(get_db),
):
    """R13：读账号权限（模板默认 + 个人覆盖）。"""
    from app.core.errors import NotFoundError
    from app.services.perms import load_user_perms

    target = db.query(SysUser).filter(SysUser.id == user_id).first()
    if not target:
        raise NotFoundError("用户不存在")
    p = load_user_perms(db, target)
    role_row = db.query(SysRole).filter(SysRole.code == target.role).first()
    return {
        "user_id": user_id,
        "role": target.role,
        "role_name": role_row.name if role_row else target.role,
        "permissions": p,
        "customized": db.query(SysUserPermission).filter(SysUserPermission.user_id == user_id).count() > 0,
    }


@router.put("/users/{user_id}/permissions")
def put_user_permissions(
    user_id: int,
    data: dict,
    operator: SysUser = Depends(_manage_perms),
    db: Session = Depends(get_db),
):
    """R13：批量保存权限点。body={"permissions": {"customers.read": "all", ...}}——
    与模板一致的键自动省略（回退模板）；admin 自身管理权硬保底不可关。"""
    from app.core.errors import BadRequestError, NotFoundError
    from app.services.perm_defs import PERM_TREE
    from app.services.perms import invalidate_user_perms, load_role_flat

    target = db.query(SysUser).filter(SysUser.id == user_id).first()
    if not target:
        raise NotFoundError("用户不存在")
    perms_in = data.get("permissions")
    if not isinstance(perms_in, dict):
        raise BadRequestError("body 需要 {permissions: {}}")
    valid_scopes = {"none", "self", "team", "collab", "custom", "all"}
    # 过滤掉不在 PERM_TREE 中的冗余键（历史数据/前端全量回写），不报错
    perms_in = {
        k: v for k, v in perms_in.items()
        if isinstance(k, str) and "." in k
        and k.split(".", 1)[0] in PERM_TREE
        and k.split(".", 1)[1] in {a for a, _ in PERM_TREE[k.split(".", 1)[0]]}
        and v in valid_scopes
    }
    role_row = db.query(SysRole).filter(SysRole.code == target.role).first()
    if role_row is not None and role_row.is_locked:
        for guard in ("users.manage", "permissions.manage"):
            if perms_in.get(guard) == "none":
                raise BadRequestError("不能关闭管理员自身的用户/权限管理能力")
    # R15：diff 基准必须是「保存这一刻」的角色矩阵（角色模板已可编辑，
    # 不能用旧模板值，否则会把已经改掉的模板值固化成人身差异）
    tpl_flat = load_role_flat(db, target.role)
    # R14 自动化：旧「生效权限」快照（角色矩阵 + 个人覆盖，delete 前取），保存后对比出开通/关闭明细
    old_effective = dict(tpl_flat)
    old_effective.update(
        {p.perm_key: p.scope for p in db.query(SysUserPermission).filter(SysUserPermission.user_id == user_id).all()}
    )
    db.query(SysUserPermission).filter(SysUserPermission.user_id == user_id).delete()
    for k, v in perms_in.items():
        if tpl_flat.get(k) != v:
            db.add(SysUserPermission(user_id=user_id, perm_key=k, scope=v))
    db.commit()
    invalidate_user_perms(user_id)
    # 新生效权限 = 角色矩阵 + 本次落库的个人覆盖行（重新读库，勿用旧快照做基底）
    new_effective = load_role_flat(db, target.role)
    new_effective.update(
        {p.perm_key: p.scope for p in db.query(SysUserPermission).filter(SysUserPermission.user_id == user_id).all()}
    )
    _emit_permission_change(db, operator, target, old_effective, new_effective)
    return {"ok": True}


def _emit_permission_change(db: Session, operator: SysUser, target: SysUser, old_perms: dict, new_perms: dict) -> None:
    """R14：权限开通/关闭 → 通知当事用户（明细进通知正文）。失败不影响权限保存。

    R16-14：明细改成中文人话——原来直接拼权限点原文（"线索池·create、线索池·update"），
    业务同事看不懂；改成按模块归组、动作用 PERM_TREE 里的中文名。

    R16-15：再往「大白话」走一步——去掉「开通：」「关闭：」这种标签式开头，写成一句
    完整的话（操作人挪到通知标题里，正文只讲"给了你什么/拿走了什么"）：
    "系统管理员给你开通了「线索池」的新建/导入、编辑权限。"
    "系统管理员收回了你「产品库」的编辑权限。"
    """
    import re
    from uuid import uuid4

    from app.automation.event_bus import DomainEvent, emit_or_rollback
    from app.services.perm_defs import MODULE_LABELS, PERM_TREE

    act_labels = {mod: {a: lab for a, lab in acts} for mod, acts in PERM_TREE.items()}

    def act_cn(mod: str, act: str) -> str:
        """动作中文名；label 里带括号说明的（如「导入(跟create)」）只取主名。"""
        lab = act_labels.get(mod, {}).get(act, act)
        return re.sub(r"[（(].*?[)）]", "", lab).strip() or act

    def phrase(keys: list[str]) -> str:
        """['leads.create','leads.update'] → '「线索池」的新建/导入、编辑权限'

        末尾只带一个「权限」，多模块时不会变成「A」的编辑权限、「B」的新建权限。
        """
        by_mod: dict[str, list[str]] = {}
        for key in keys:
            mod, act = key.split(".", 1)
            by_mod.setdefault(MODULE_LABELS.get(mod, mod), []).append(act_cn(mod, act))
        return "、".join(f"「{m}」的{'、'.join(a)}" for m, a in by_mod.items()) + "权限"

    opened = [k for k, v in sorted(new_perms.items()) if v != "none" and old_perms.get(k, "none") == "none"]
    closed = [k for k, v in sorted(new_perms.items()) if v == "none" and old_perms.get(k, "none") != "none"]
    if not opened and not closed:
        return
    said: list[str] = []
    if opened:
        said.append(f"给你开通了{phrase(opened)}")
    if closed:
        said.append(f"收回了你{phrase(closed)}")
    detail = "，同时还".join(said) + "。"
    # 通知正文列宽 500，一次性勾很多权限时截断，避免插入失败
    if len(detail) > 380:
        detail = detail[:377] + "…"
    try:
        emit_or_rollback(
            db,
            DomainEvent(
                type="record_updated",
                table="sys_user_permissions",
                record_id=target.id,
                record=target,
                semantic=f"perm{uuid4().hex[:8]}",  # 每次变更独立幂等键（同一秒内多次调整互不吞并）
                extras={"detail": detail, "operator": operator.name or operator.username},
            ),
        )
        db.commit()
    except Exception:
        pass  # 通知链路异常不阻断权限保存
