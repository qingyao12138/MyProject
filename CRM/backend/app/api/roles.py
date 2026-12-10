"""R15 角色模板接口：角色库新建 / 改名 / 停用 + 权限矩阵读写。

鉴权统一走 `permissions.manage` 权限点（不新增权限点，避免「谁能授权角色管理」的自举问题）。
admin 角色 is_locked，保证系统里始终有人能管权限。

角色不提供删除：`sys_users.role` 存的是角色 code，且 `manager/sales/ops` 被业务代码直接引用，
删角色会让在用账号的角色解析悬空。不再需要时一律「停用」（不再出现在分配下拉，在用的人权限不变）。
"""

from fastapi import APIRouter, Depends
from sqlalchemy import func
from sqlalchemy.orm import Session

from app.api.deps import require_permission
from app.core.errors import BadRequestError, NotFoundError
from app.db.session import get_db
from app.models.sys import SysRole, SysRolePermission, SysUser, SysUserPermission
from app.schemas.role import RoleCreate, RoleOut, RoleUpdate
from app.services.perm_defs import PERM_TREE, flatten_template
from app.services.perms import load_role_flat

router = APIRouter(tags=["roles"])

_guard = require_permission("permissions.manage", "管理角色")


def _get_role(db: Session, role_id: int) -> SysRole:
    role = db.query(SysRole).filter(SysRole.id == role_id).first()
    if not role:
        raise NotFoundError("角色不存在")
    return role


def _counts(db: Session) -> dict[str, int]:
    rows = db.query(SysUser.role, func.count(SysUser.id)).group_by(SysUser.role).all()
    return {code: n for code, n in rows}


def _to_out(role: SysRole, user_count: int = 0) -> RoleOut:
    return RoleOut(
        id=role.id, code=role.code, name=role.name, description=role.description,
        is_builtin=role.is_builtin, is_locked=role.is_locked, is_active=role.is_active,
        sort=role.sort, user_count=user_count,
    )


def _next_code(db: Session) -> str:
    """自动编码：role1/role2…（code 只是技术标识，界面展示用 name）。"""
    n = 0
    while True:
        n += 1
        code = f"role{n}"
        if not db.query(SysRole.id).filter(SysRole.code == code).first():
            return code


def _role_users(db: Session, role_code: str) -> list[SysUser]:
    return db.query(SysUser).filter(SysUser.role == role_code).all()


def _clean_matrix(data: dict) -> dict[str, str]:
    """过滤 PERM_TREE 之外或非法 scope 的键（与个人权限接口同口径）。"""
    valid_scopes = {"none", "self", "team", "collab", "custom", "all"}
    out: dict[str, str] = {}
    for k, v in (data or {}).items():
        if not isinstance(k, str) or "." not in k:
            continue
        mod, act = k.split(".", 1)
        if mod not in PERM_TREE or act not in {a for a, _ in PERM_TREE[mod]}:
            continue
        if v not in valid_scopes:
            continue
        out[k] = v
    return out


def _write_matrix(db: Session, role: SysRole, matrix: dict[str, str]) -> None:
    """diff 落库：只存「与角色基线不同」的键。

    - 内置角色基线 = 代码模板（未编辑的键跟随模板，将来新增模块自动可见）；
    - 自定义角色基线 = 全 none（未配置的键一律关闭）。
    """
    base = flatten_template(role.code) if role.is_builtin else {}
    db.query(SysRolePermission).filter(SysRolePermission.role_id == role.id).delete()
    for key, scope in matrix.items():
        if base.get(key, "none") != scope:
            db.add(SysRolePermission(role_id=role.id, perm_key=key, scope=scope))


@router.get("/roles", response_model=list[RoleOut])
def list_roles(operator: SysUser = Depends(_guard), db: Session = Depends(get_db)):
    counts = _counts(db)
    rows = db.query(SysRole).order_by(SysRole.sort, SysRole.id).all()
    return [_to_out(r, counts.get(r.code, 0)) for r in rows]


@router.get("/roles/options")
def role_options(operator: SysUser = Depends(_guard), db: Session = Depends(get_db)):
    """分配下拉：只返回启用中的角色（停用角色不再可分配）。"""
    rows = (
        db.query(SysRole)
        .filter(SysRole.is_active.is_(True))
        .order_by(SysRole.sort, SysRole.id)
        .all()
    )
    return [{"id": r.id, "code": r.code, "name": r.name, "is_locked": r.is_locked} for r in rows]


@router.post("/roles", response_model=RoleOut)
def create_role(data: RoleCreate, operator: SysUser = Depends(_guard), db: Session = Depends(get_db)):
    name = data.name.strip()
    if not name:
        raise BadRequestError("角色名称不能为空")
    if db.query(SysRole.id).filter(SysRole.name == name).first():
        raise BadRequestError("角色名称已存在")
    code = data.code
    if code:
        if db.query(SysRole.id).filter(SysRole.code == code).first():
            raise BadRequestError("角色编码已存在")
    else:
        code = _next_code(db)

    copy_from = data.copy_from or "sales"
    src = db.query(SysRole).filter(SysRole.code == copy_from).first()
    if not src:
        raise BadRequestError(f"复制来源角色不存在：{copy_from}")
    matrix = load_role_flat(db, copy_from)

    role = SysRole(
        code=code, name=name, description=data.description,
        is_builtin=False, is_locked=False, is_active=True, sort=src.sort + 1,
    )
    db.add(role)
    db.flush()
    _write_matrix(db, role, matrix)

    from app.services.audit import write_audit

    write_audit(db, table_name="sys_roles", record_id=role.id, action="create",
                operator_id=operator.id, changed={"name": {"old": None, "new": name}})
    db.commit()
    db.refresh(role)
    return _to_out(role, 0)


@router.put("/roles/{role_id}", response_model=RoleOut)
def update_role(role_id: int, data: RoleUpdate, operator: SysUser = Depends(_guard), db: Session = Depends(get_db)):
    role = _get_role(db, role_id)
    if role.is_locked:
        raise BadRequestError("内置管理员角色不可修改")
    touched = data.model_fields_set
    old = {"name": role.name, "is_active": role.is_active, "sort": role.sort}

    if data.name is not None and data.name.strip() != role.name:
        new_name = data.name.strip()
        if not new_name:
            raise BadRequestError("角色名称不能为空")
        if db.query(SysRole.id).filter(SysRole.name == new_name, SysRole.id != role.id).first():
            raise BadRequestError("角色名称已存在")
        role.name = new_name
    if "description" in touched:
        role.description = data.description
    if data.is_active is not None:
        role.is_active = data.is_active
    if data.sort is not None:
        role.sort = data.sort

    from app.services.audit import diff_fields, write_audit

    changed = diff_fields(
        old,
        {"name": role.name, "is_active": role.is_active, "sort": role.sort},
    )
    if changed:
        write_audit(db, table_name="sys_roles", record_id=role.id, action="update",
                    operator_id=operator.id, changed=changed)
    db.commit()
    db.refresh(role)
    return _to_out(role, len(_role_users(db, role.code)))


@router.get("/roles/{role_id}/permissions")
def get_role_permissions(role_id: int, operator: SysUser = Depends(_guard), db: Session = Depends(get_db)):
    role = _get_role(db, role_id)
    users = _role_users(db, role.code)
    ids = [u.id for u in users]
    customized = 0
    if ids:
        customized = (
            db.query(func.count(func.distinct(SysUserPermission.user_id)))
            .filter(SysUserPermission.user_id.in_(ids))
            .scalar()
            or 0
        )
    return {
        "role": _to_out(role, len(users)),
        "permissions": load_role_flat(db, role.code),
        "user_count": len(users),
        "customized_users": customized,
    }


@router.put("/roles/{role_id}/permissions")
def put_role_permissions(
    role_id: int, data: dict,
    operator: SysUser = Depends(_guard), db: Session = Depends(get_db),
):
    """保存角色矩阵（全量提交）。body={"permissions": {"customers.read": "team", ...}}

    返回受影响人数，供前端提示「保存后 N 人立即生效」。
    """
    role = _get_role(db, role_id)
    if role.is_locked:
        raise BadRequestError("内置管理员角色不可修改")
    perms_in = data.get("permissions")
    if not isinstance(perms_in, dict):
        raise BadRequestError("body 需要 {permissions: {}}")
    matrix = _clean_matrix(perms_in)

    old = load_role_flat(db, role.code)
    _write_matrix(db, role, matrix)

    from app.services.audit import write_audit

    changed_keys = {
        k: {"old": old.get(k, "none"), "new": v}
        for k, v in matrix.items() if old.get(k, "none") != v
    }
    if changed_keys:
        write_audit(db, table_name="sys_roles", record_id=role.id, action="update",
                    operator_id=operator.id, changed={"permissions": changed_keys})
    db.commit()
    return {
        "ok": True,
        "affected_users": len(_role_users(db, role.code)),
        "changed_keys": len(changed_keys),
    }
