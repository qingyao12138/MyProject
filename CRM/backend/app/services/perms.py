"""R13 权限引擎：加载账号权限（个人配置 > 角色模板），提供判定接口。

ensure_can_write / scoped_query 内部改为调本模块——对外签名不变，
无个人配置时行为与旧硬编码完全一致（模板=现状）。
"""

from sqlalchemy.orm import Session

from app.core.errors import ForbiddenError
from app.models.sys import SysRole, SysRolePermission, SysUser, SysUserPermission
from app.services.perm_defs import flatten_template


def load_role_flat(db: Session, role_code: str) -> dict[str, str]:
    """R15：读角色模板矩阵（不含个人覆盖）。

    - 内置角色：库里存的行优先，缺失键回退代码模板（后续版本新增模块时自动可见）；
    - 自定义角色：库里有什么算什么，缺失键一律按 none（新模块默认不开放）；
    - 角色行不存在（脏数据/未迁移）：按内置模板兜底，避免锁死登录。
    """
    role = db.query(SysRole).filter(SysRole.code == role_code).first()
    if role is None:
        return flatten_template(role_code)
    base = flatten_template(role_code) if role.is_builtin else {}
    rows = db.query(SysRolePermission).filter(SysRolePermission.role_id == role.id).all()
    for row in rows:
        base[row.perm_key] = row.scope
    return base


def _flatten(db: Session, role: str, rows: list[SysUserPermission]) -> dict[str, str]:
    """角色模板打底，个人配置覆盖（R15：模板来源由代码改为 sys_roles）。"""
    flat = load_role_flat(db, role)
    for row in rows:
        flat[row.perm_key] = row.scope
    return flat


def load_user_perms(db: Session, user: SysUser) -> dict[str, str]:
    """直查角色矩阵 + 个人配置行（单表索引查询，毫秒级；不做进程缓存，
    避免 user_id 复用/多会话串权限——保存权限后即时生效，无需失效机制）。"""
    rows = db.query(SysUserPermission).filter(SysUserPermission.user_id == user.id).all()
    return _flatten(db, user.role, rows)


def invalidate_user_perms(user_id: int) -> None:
    """保留接口（直查模式下无需失效，恒即时生效）。"""
    return None


def perm_scope(perms: dict[str, str], key: str, default: str = "none") -> str:
    return perms.get(key, default)


def can(perms: dict[str, str], key: str) -> bool:
    return perms.get(key, "none") != "none"


def ensure_action(perms: dict[str, str], module: str, action: str, label: str = "") -> None:
    """写动作判定：无权限点 → 403。"""
    if not can(perms, f"{module}.{action}"):
        raise ForbiddenError(f"当前账号无权{label or '执行该操作'}（{module}.{action} 已被管理员关闭）")


def read_scope(perms: dict[str, str], module: str) -> str:
    return perm_scope(perms, f"{module}.read", "none")


def module_scope(perms: dict[str, str], module: str, default: str = "all") -> str:
    """模块「生效范围」——该模块全部操作共用同一个范围（R14 定稿）。

    范围存于 `{module}.read`（界面每组一个「生效范围」下拉），写动作的权限点只表示
    「开/关」（none=关，其余=开），不再各自携带独立范围。历史上按动作写入的不同值
    一律以模块范围为准，避免「客户改成全部、跟进仍按仅本人」这类割裂。
    read 关闭或缺失时，回退到该模块任一已开启动作的范围，再回退 default。
    """
    v = perms.get(f"{module}.read")
    if v and v != "none":
        return v
    prefix = f"{module}."
    for key, s in perms.items():
        if key.startswith(prefix) and s != "none":
            return s
    return default


def check_write_scope(db: Session, user: SysUser, module: str, record_owner_id: int | None, action: str = "update") -> None:
    """R13 写操作数据归属校验——按模块「生效范围」控制能操作谁的记录。

    scope=self：仅本人；scope=team：本人+团队成员（R14 主管默认）；
    scope=custom：本人+指定成员；scope=all：不限；none 已被 ensure_can_write 拦截。
    范围取模块级（见 module_scope），同一模块下「查看/编辑/转移/转商机」等口径一致。
    record 的 owner 不在范围内时返回 404（不泄露存在性）。
    R14 线索池例外：公共池语义——动作开启即可操作全池，不校验归属（与查看总开关同口径）。
    """
    if module == "leads":
        return
    perms = load_user_perms(db, user)
    scope = module_scope(perms, module)
    if scope in ("none",):
        return  # 已被 ensure_can_write 拦截，不会到这里
    if scope == "all" or record_owner_id is None:
        return
    if scope == "team":
        from app.services.scoping import team_user_ids

        if record_owner_id in team_user_ids(db, user):
            return
        from app.core.errors import NotFoundError

        raise NotFoundError("记录不存在")
    if scope == "custom":
        # R14 指定成员：本人 + 管理员勾选的人（与读范围同口径，名单按用户全局一份）
        from app.models.sys import SysUserScopeUser

        target_ids = {tid for (tid,) in db.query(SysUserScopeUser.target_user_id).filter(SysUserScopeUser.user_id == user.id).all()}
        if record_owner_id == user.id or record_owner_id in target_ids:
            return
        from app.core.errors import NotFoundError

        raise NotFoundError("记录不存在")
    if record_owner_id != user.id:
        from app.core.errors import NotFoundError

        raise NotFoundError("记录不存在")
