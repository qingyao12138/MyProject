"""认证与用户管理 service。"""

from uuid import uuid4

from sqlalchemy.orm import Session

from app.core.config import get_settings
from app.core.errors import BadRequestError, DuplicateError, ForbiddenError, NotFoundError, UnauthorizedError
from app.core.rate_limit import ensure_not_blocked, record_failure
from app.core.security import (
    create_access_token,
    create_refresh_token,
    decode_token,
    hash_password,
    verify_password,
    verify_password_or_dummy,
)
from app.models.sys import SysRole, SysUser
from app.schemas.auth import LoginRequest, TokenPair, UserCreate, UserUpdate
from app.services.scoping import ROLE_ADMIN, ROLE_SALES


def _require_manage(db: Session, operator: SysUser, key: str, action: str) -> None:
    """R15：管理入口改按权限点判断（自定义角色被授予 users.manage 后也能管用户）。"""
    from app.services.perms import can, load_user_perms

    if not can(load_user_perms(db, operator), key):
        raise ForbiddenError(f"当前账号无权{action}")


def _role_is_locked(db: Session, code: str) -> bool:
    role = db.query(SysRole).filter(SysRole.code == code).first()
    if role is not None:
        return role.is_locked
    return code == ROLE_ADMIN  # 迁移前的兜底


def _validate_assignable_role(db: Session, operator: SysUser, code: str) -> SysRole:
    role = db.query(SysRole).filter(SysRole.code == code).first()
    if role is None:
        raise BadRequestError(f"角色不存在：{code}")
    if not role.is_active:
        raise BadRequestError(f"角色「{role.name}」已停用，不能分配")
    # 防提权：只有管理员角色的人才能把别人设为管理员角色
    if role.is_locked and not _role_is_locked(db, operator.role):
        raise BadRequestError("只有管理员可以把用户设为管理员角色")
    return role


def _default_role_code(db: Session) -> str:
    """未指定角色时的默认值：优先「销售」，其次 sort 最小的非锁定启用角色。

    绝不回退到 is_locked（管理员）——避免一处漏传就建出管理员账号。
    """
    preferred = (
        db.query(SysRole)
        .filter(SysRole.code == ROLE_SALES, SysRole.is_active.is_(True))
        .first()
    )
    if preferred:
        return preferred.code
    role = (
        db.query(SysRole)
        .filter(SysRole.is_active.is_(True), SysRole.is_locked.is_(False))
        .order_by(SysRole.sort, SysRole.id)
        .first()
    )
    return role.code if role else ROLE_SALES


def login(db: Session, data: LoginRequest) -> TokenPair:
    settings = get_settings()
    key = f"login:{data.username}"
    # 防爆破：窗口内失败次数超限拒绝（不区分账号是否存在）
    ensure_not_blocked(key, settings.LOGIN_RATE_LIMIT, settings.LOGIN_RATE_WINDOW_SECONDS)
    user = db.query(SysUser).filter(SysUser.username == data.username).first()
    if not verify_password_or_dummy(data.password, user.password_hash if user else None):
        record_failure(key, settings.LOGIN_RATE_WINDOW_SECONDS)
        # 黑盒 NEW-08：失败原因留痕，便于排查间歇性 401
        import logging

        logging.getLogger("auth").warning(
            "login failed: username=%s user_found=%s active=%s",
            data.username, bool(user), bool(user and user.is_active),
        )
        raise UnauthorizedError("用户名或密码错误")
    if not user.is_active:
        logging.getLogger("auth").warning("login failed (inactive): username=%s", data.username)
        raise UnauthorizedError("账号已停用")
    # refresh 轮换：每次签发新 jti，旧 refresh 自动失效（黑盒 BUG-14）
    jti = uuid4().hex
    user.refresh_jti = jti
    db.commit()
    return TokenPair(
        access_token=create_access_token(user.id, user.role),
        refresh_token=create_refresh_token(user.id, user.role, jti),
    )


def refresh(db: Session, refresh_token: str) -> TokenPair:
    payload = decode_token(refresh_token, expected_type="refresh")
    user = db.query(SysUser).filter(SysUser.id == int(payload["sub"])).first()
    if not user or not user.is_active:
        raise UnauthorizedError("账号不存在或已停用")
    # jti 不匹配 = 旧 refresh 被重复使用（已轮换/被盗）→ 拒绝
    if payload.get("jti") != user.refresh_jti:
        raise UnauthorizedError("登录已过期，请重新登录")
    jti = uuid4().hex
    user.refresh_jti = jti
    db.commit()
    return TokenPair(
        access_token=create_access_token(user.id, user.role),
        refresh_token=create_refresh_token(user.id, user.role, jti),
    )


def get_user(db: Session, user_id: int) -> SysUser:
    user = db.query(SysUser).filter(SysUser.id == user_id).first()
    if not user:
        raise NotFoundError("用户不存在")
    return user


def change_own_password(db: Session, user: SysUser, old_password: str, new_password: str) -> None:
    if not verify_password(old_password, user.password_hash):
        raise BadRequestError("原密码错误")
    user.password_hash = hash_password(new_password)
    db.commit()


def create_user(operator: SysUser, db: Session, data: UserCreate) -> SysUser:
    _require_manage(db, operator, "users.manage", "创建用户")
    if db.query(SysUser).filter(SysUser.username == data.username).first():
        raise DuplicateError("用户名已存在")
    role_code = data.role or _default_role_code(db)
    _validate_assignable_role(db, operator, role_code)
    user = SysUser(
        username=data.username,
        password_hash=hash_password(data.password),
        name=data.name,
        role=role_code,
        is_active=True,
        manager_id=data.manager_id,
    )
    db.add(user)
    db.flush()
    from app.services.audit import write_audit

    write_audit(db, table_name="sys_users", record_id=user.id, action="create",
                operator_id=operator.id, changed={"username": {"old": None, "new": user.username}})
    db.commit()
    db.refresh(user)
    return user


def update_user(operator: SysUser, db: Session, user_id: int, data: UserUpdate) -> SysUser:
    _require_manage(db, operator, "users.manage", "修改用户")
    user = get_user(db, user_id)

    if data.manager_id is not None:
        user.manager_id = data.manager_id

    # 黑盒 BUG-1：禁止修改自己的角色/停用自己（防管理员自降级锁死）
    if user.id == operator.id:
        if data.role is not None and data.role != user.role:
            raise BadRequestError("不能修改自己的角色")
        if data.is_active is not None and not data.is_active:
            raise BadRequestError("不能停用自己")

    if data.role is not None and data.role != user.role:
        _validate_assignable_role(db, operator, data.role)

    # 系统必须保留至少一个启用的管理员（R15：按 is_locked 角色判定）
    if data.role is not None and _role_is_locked(db, user.role) and not _role_is_locked(db, data.role):
        locked_codes = [
            code for (code,) in db.query(SysRole.code).filter(SysRole.is_locked.is_(True)).all()
        ] or [ROLE_ADMIN]
        remaining = (
            db.query(SysUser)
            .filter(
                SysUser.role.in_(locked_codes),
                SysUser.is_active.is_(True),
                SysUser.id != user.id,
            )
            .count()
        )
        if remaining == 0:
            raise BadRequestError("系统必须保留至少一个管理员")

    old_name, old_role, old_active = user.name, user.role, user.is_active
    if data.name is not None:
        user.name = data.name
    if data.role is not None:
        user.role = data.role
    if data.is_active is not None:
        user.is_active = data.is_active
    changed = {}
    if data.password is not None:
        user.password_hash = hash_password(data.password)
        changed["password"] = {"old": "***", "new": "***"}
    from app.services.audit import diff_fields, write_audit

    audit_diff = diff_fields(
        {"name": old_name, "role": old_role, "is_active": old_active},
        {"name": user.name, "role": user.role, "is_active": user.is_active},
    )
    audit_diff.update(changed)
    if audit_diff:
        write_audit(db, table_name="sys_users", record_id=user.id, action="update",
                    operator_id=operator.id, changed=audit_diff)
    db.commit()
    db.refresh(user)
    return user


def list_users(db: Session, requester: SysUser | None = None) -> list[SysUser]:
    """用户清单。有用户管理权 → 全量；否则（主管）只返回可分配的销售（黑盒 BUG-015：
    过滤管理员等账号，避免登录名/启用状态对主管过度暴露）。"""
    q = db.query(SysUser)
    if requester is not None:
        from app.services.perms import can, load_user_perms

        if not can(load_user_perms(db, requester), "users.manage"):
            # 团队能力本期仍绑定内置 sales（自定义角色暂不参与带团队，见 R15 §10）
            q = q.filter(SysUser.role == ROLE_SALES)
    return q.order_by(SysUser.id).all()


def delete_user(operator: SysUser, db: Session, user_id: int) -> None:
    """删除账号（线上需求）：仅 admin 可删，且仅允许删除名下无业务数据的账号。

    保护规则：
    - 不能删除自己；admin 角色账号不可删（只能停用，避免删光管理员）；
    - 名下存在 客户/线索/机会/订单/交付/跟进 任一归属数据时拒绝，并列出统计；
    - 个人通知一并清理；删除后若为最大 id 则回收自增指针，尽量保持新账号 id 连续。
    """
    _require_manage(db, operator, "users.manage", "删除用户")
    user = get_user(db, user_id)
    if user.id == operator.id:
        raise BadRequestError("不能删除自己")
    if _role_is_locked(db, user.role):
        raise BadRequestError("管理员账号不可删除，请使用停用")

    from app.models.customer import CrmCustomer
    from app.models.lead import CrmLead
    from app.models.opportunity import CrmActivity, CrmOpportunity
    from app.models.order import CrmDelivery, CrmOrder

    blocks: list[str] = []

    def _cnt(label: str, q) -> None:
        n = q.count()
        if n:
            blocks.append(f"{label}×{n}")

    _cnt("客户", db.query(CrmCustomer).filter(CrmCustomer.owner_id == user_id))
    _cnt("线索", db.query(CrmLead).filter(CrmLead.owner_id == user_id))
    _cnt("机会", db.query(CrmOpportunity).filter(CrmOpportunity.owner_id == user_id))
    _cnt("订单", db.query(CrmOrder).filter(CrmOrder.owner_id == user_id))
    _cnt("交付单", db.query(CrmDelivery).filter(CrmDelivery.owner_id == user_id))
    _cnt("跟进记录", db.query(CrmActivity).filter(CrmActivity.owner_id == user_id))
    if blocks:
        raise BadRequestError(
            "该账号名下仍有业务数据（" + "、".join(blocks) + "），请先在对应模块转移或删除后再删除账号"
        )

    from app.models.automation import CrmNotification
    from app.models.sys import CrmTeamRequest, SysUserFieldAcl, SysUserPermission, SysUserScopeUser

    db.query(CrmNotification).filter(CrmNotification.user_id == user_id).delete()
    # 个人权限配置随账号一并清理，避免残留行被后续新账号（复用 id）继承
    db.query(SysUserPermission).filter(SysUserPermission.user_id == user_id).delete()
    db.query(SysUserFieldAcl).filter(SysUserFieldAcl.user_id == user_id).delete()
    db.query(SysUserScopeUser).filter(SysUserScopeUser.user_id == user_id).delete()
    # 别人把他设为「指定成员」的行也一并失效，避免指向不存在账号
    db.query(SysUserScopeUser).filter(SysUserScopeUser.target_user_id == user_id).delete()
    # R14：团队关系——删除主管/销售时清掉待处理申请，并把其下属放回「无主管」
    db.query(CrmTeamRequest).filter(
        (CrmTeamRequest.manager_id == user_id) | (CrmTeamRequest.sales_id == user_id)
    ).delete(synchronize_session=False)
    db.query(SysUser).filter(SysUser.manager_id == user_id).update({"manager_id": None})
    from app.services.audit import write_audit

    write_audit(db, table_name="sys_users", record_id=user.id, action="delete",
                operator_id=operator.id,
                changed={"username": {"old": user.username, "new": None}})
    db.delete(user)
    db.commit()

    # id 连续性：删除的是最大 id 时收回自增指针（其余场景不重排——
    # 其他账号可能被业务数据引用，重排会破坏归属）。SQLite（测试）无此语法。
    if db.get_bind().dialect.name == "mysql":
        from sqlalchemy import func, text

        max_id = db.query(func.max(SysUser.id)).scalar() or 0
        db.execute(text(f"ALTER TABLE sys_users AUTO_INCREMENT = {max_id + 1}"))
        db.commit()
