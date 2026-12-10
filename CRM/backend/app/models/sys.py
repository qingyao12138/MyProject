"""系统表：用户 / 字典 / 审计（02 文档 §2）。"""

from datetime import datetime

from sqlalchemy import JSON, BigInteger, Boolean, DateTime, Integer, String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class SysUser(Base, TimestampMixin):
    __tablename__ = "sys_users"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    username: Mapped[str] = mapped_column(String(50), nullable=False, unique=True)
    password_hash: Mapped[str] = mapped_column(String(120), nullable=False)
    name: Mapped[str] = mapped_column(String(50), nullable=False)
    role: Mapped[str] = mapped_column(String(30), nullable=False)  # R15：角色编码（sys_roles.code）
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    refresh_jti: Mapped[str | None] = mapped_column(String(40), nullable=True)  # refresh 轮换标识（黑盒 BUG-14）
    manager_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)  # 分管主管（销售 → 主管的 user_id）
    scope_preference: Mapped[str | None] = mapped_column(String(10), nullable=True)  # 主管自助范围：self/team/all（null=角色默认）


class SysRole(Base, TimestampMixin):
    """R15 角色模板：角色库（全公司一份，仅管理员维护）。

    code 即写入 sys_users.role 的值；is_locked 的角色（admin）不可改权限、不可删、不可停用。
    """

    __tablename__ = "sys_roles"
    __table_args__ = (
        UniqueConstraint("code", name="uk_role_code"),
        UniqueConstraint("name", name="uk_role_name"),
    )

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    code: Mapped[str] = mapped_column(String(30), nullable=False)
    name: Mapped[str] = mapped_column(String(50), nullable=False)
    description: Mapped[str | None] = mapped_column(String(200), nullable=True)
    is_builtin: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    is_locked: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    sort: Mapped[int] = mapped_column(Integer, nullable=False, default=0)


class SysRolePermission(Base, TimestampMixin):
    """R15 角色权限矩阵：角色 → perm_key → scope（与 sys_user_permissions 同构）。"""

    __tablename__ = "sys_role_permissions"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    role_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    perm_key: Mapped[str] = mapped_column(String(60), nullable=False)
    scope: Mapped[str] = mapped_column(String(10), nullable=False, default="none")


class SysUserPermission(Base, TimestampMixin):
    """R13 动态权限：个人权限点覆盖角色模板（perm_key="模块.动作"，scope=none/self/team/collab/custom/all）。"""

    __tablename__ = "sys_user_permissions"
    __table_args__ = ({"comment": "R13 动态权限开关"},)

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    user_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    perm_key: Mapped[str] = mapped_column(String(60), nullable=False)  # customers.update
    scope: Mapped[str] = mapped_column(String(10), nullable=False, default="none")  # none/self/team/collab/custom/all


class SysUserFieldAcl(Base, TimestampMixin):
    """R13 权限二期：字段级 ACL（mode=edit/readonly/mask/hide）。"""

    __tablename__ = "sys_user_field_acls"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    user_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    table_name: Mapped[str] = mapped_column(String(30), nullable=False)
    field_name: Mapped[str] = mapped_column(String(40), nullable=False)
    mode: Mapped[str] = mapped_column(String(10), nullable=False, default="edit")


class SysUserScopeUser(Base, TimestampMixin):
    """R13 指定人员范围：user_id 能看到 target_user_id 名下的数据（不限个数）。"""

    __tablename__ = "sys_user_scope_users"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    user_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    target_user_id: Mapped[int] = mapped_column(BigInteger, nullable=False)


class CrmTeamRequest(Base, TimestampMixin):
    """团队关系申请：主管邀请销售入队（invite）/ 销售申请离队（leave）。

    status：pending 待对方处理 / accepted 已同意 / declined 已拒绝 / cancelled 已撤回。
    同意入队时写回 sys_users.manager_id；同意离队时置空。
    """

    __tablename__ = "crm_team_requests"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    kind: Mapped[str] = mapped_column(String(10), nullable=False)  # invite/leave
    manager_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    sales_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    status: Mapped[str] = mapped_column(String(10), nullable=False, default="pending")
    message: Mapped[str | None] = mapped_column(String(200), nullable=True)
    resolved_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True)
    resolved_by: Mapped[int | None] = mapped_column(BigInteger, nullable=True)


class SysDictOption(Base):
    __tablename__ = "sys_dict_options"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    dict_type: Mapped[str] = mapped_column(String(40), nullable=False, index=True)
    value: Mapped[str] = mapped_column(String(60), nullable=False)
    label: Mapped[str] = mapped_column(String(60), nullable=False)
    sort: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)


class SysAuditLog(Base):
    __tablename__ = "sys_audit_logs"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    table_name: Mapped[str] = mapped_column(String(40), nullable=False)
    record_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    action: Mapped[str] = mapped_column(String(20), nullable=False)  # create/update/state_change/assign/delete
    changed: Mapped[dict | None] = mapped_column(JSON, nullable=True)  # {"field": {"old": x, "new": y}}
    operator_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)
