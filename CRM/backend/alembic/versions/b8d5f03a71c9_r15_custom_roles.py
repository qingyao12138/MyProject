"""R15 自定义角色：sys_roles + sys_role_permissions

Revision ID: b8d5f03a71c9
Revises: f1a2b3c4d5e6
Create Date: 2026-10-20

注意：内置角色的权限矩阵以「本文件内联快照」为准，**不 import app.services.perm_defs**，
否则将来改代码模板会让这条历史迁移在不同时间执行出不同结果。
"""
from alembic import op
import sqlalchemy as sa

revision = "b8d5f03a71c9"
down_revision = "f1a2b3c4d5e6"
branch_labels = None
depends_on = None

# 内置角色（code, name, description, is_locked, sort）
_BUILTIN_ROLES = [
    ("admin", "管理员", "系统管理员，全部权限，不可修改", 1, 0),
    ("manager", "主管", "销售主管，管理团队成员与业务数据", 0, 1),
    ("sales", "销售", "销售人员，负责自己名下的客户与商机", 0, 2),
    ("ops", "运营", "运营人员，负责交付与产品库", 0, 3),
]

# 2026-10-20 迁移时刻的模板快照（与当时 perm_defs 输出逐键一致）
_ROLE_SNAPSHOT: dict[str, dict[str, str]] = {
    "admin": {
        "customers.read": "all", "customers.create": "all", "customers.update": "all",
        "customers.transfer": "all", "contacts.read": "all", "contacts.create": "all",
        "contacts.update": "all", "contacts.delete": "all", "activities.read": "all",
        "activities.create": "all", "activities.update": "all", "activities.delete": "all",
        "activities.to_business": "all", "opportunities.read": "all", "opportunities.create": "all",
        "opportunities.update": "all", "opportunities.to_order": "all", "orders.read": "all",
        "orders.create": "all", "orders.update": "all", "orders.to_delivery": "all",
        "orders.upload_contract": "all", "orders.mark_paid": "all", "products.read": "all",
        "products.create": "all", "products.update": "all", "deliveries.read": "all",
        "deliveries.create": "all", "deliveries.update": "all", "deliveries.advance": "all",
        "leads.read": "all", "leads.create": "all", "leads.import": "all",
        "leads.update": "all", "leads.invalidate": "all", "leads.convert": "all",
        "users.manage": "all", "permissions.manage": "all", "dicts.manage": "all",
        "numbering.manage": "all", "automation.manage": "all", "audit.read": "all",
        "dashboard.read": "all",
    },
    "manager": {
        "customers.read": "team", "customers.create": "all", "customers.update": "team",
        "customers.transfer": "team", "contacts.read": "team", "contacts.create": "all",
        "contacts.update": "team", "contacts.delete": "team", "activities.read": "team",
        "activities.create": "all", "activities.update": "team", "activities.delete": "team",
        "activities.to_business": "team", "opportunities.read": "team", "opportunities.create": "all",
        "opportunities.update": "team", "opportunities.to_order": "team", "orders.read": "team",
        "orders.create": "all", "orders.update": "team", "orders.to_delivery": "team",
        "orders.upload_contract": "team", "orders.mark_paid": "team", "products.read": "all",
        "products.create": "none", "products.update": "none", "deliveries.read": "team",
        "deliveries.create": "all", "deliveries.update": "team", "deliveries.advance": "team",
        "leads.read": "all", "leads.create": "all", "leads.import": "all",
        "leads.update": "all", "leads.invalidate": "all", "leads.convert": "all",
        "users.manage": "none", "permissions.manage": "none", "dicts.manage": "none",
        "numbering.manage": "none", "automation.manage": "none", "audit.read": "all",
        "dashboard.read": "all",
    },
    "sales": {
        "customers.read": "self", "customers.create": "all", "customers.update": "self",
        "customers.transfer": "none", "contacts.read": "self", "contacts.create": "all",
        "contacts.update": "self", "contacts.delete": "none", "activities.read": "self",
        "activities.create": "all", "activities.update": "self", "activities.delete": "none",
        "activities.to_business": "self", "opportunities.read": "self", "opportunities.create": "all",
        "opportunities.update": "self", "opportunities.to_order": "self", "orders.read": "self",
        "orders.create": "all", "orders.update": "self", "orders.upload_contract": "self",
        "orders.to_delivery": "self", "orders.mark_paid": "self", "products.read": "all",
        "products.create": "none", "products.update": "none", "deliveries.read": "collab",
        "deliveries.create": "none", "deliveries.update": "none", "deliveries.advance": "none",
        "leads.read": "all", "leads.create": "none", "leads.import": "none",
        "leads.update": "none", "leads.invalidate": "all", "leads.convert": "all",
        "users.manage": "none", "permissions.manage": "none", "dicts.manage": "none",
        "numbering.manage": "none", "automation.manage": "none", "audit.read": "none",
        "dashboard.read": "none",
    },
    "ops": {
        "customers.read": "all", "customers.create": "none", "customers.update": "none",
        "customers.transfer": "none", "contacts.read": "all", "contacts.create": "none",
        "contacts.update": "none", "contacts.delete": "none", "activities.read": "all",
        "activities.create": "none", "activities.update": "none", "activities.delete": "none",
        "activities.to_business": "none", "opportunities.read": "none", "opportunities.create": "none",
        "opportunities.update": "none", "opportunities.to_order": "none", "orders.read": "all",
        "orders.create": "none", "orders.update": "none", "orders.to_delivery": "none",
        "orders.upload_contract": "none", "orders.mark_paid": "none", "products.read": "all",
        "products.create": "all", "products.update": "all", "deliveries.read": "all",
        "deliveries.create": "all", "deliveries.update": "all", "deliveries.advance": "all",
        "leads.read": "none", "leads.create": "none", "leads.import": "none",
        "leads.update": "none", "leads.invalidate": "none", "leads.convert": "none",
        "users.manage": "none", "permissions.manage": "none", "dicts.manage": "none",
        "numbering.manage": "none", "automation.manage": "none", "audit.read": "none",
        "dashboard.read": "all",
    },
}


def upgrade() -> None:
    role_table = op.create_table(
        "sys_roles",
        sa.Column("id", sa.BigInteger().with_variant(sa.Integer, "sqlite"), primary_key=True, autoincrement=True),
        sa.Column("code", sa.String(30), nullable=False),
        sa.Column("name", sa.String(50), nullable=False),
        sa.Column("description", sa.String(200), nullable=True),
        sa.Column("is_builtin", sa.Boolean, nullable=False, server_default=sa.text("0")),
        sa.Column("is_locked", sa.Boolean, nullable=False, server_default=sa.text("0")),
        sa.Column("is_active", sa.Boolean, nullable=False, server_default=sa.text("1")),
        sa.Column("sort", sa.Integer, nullable=False, server_default=sa.text("0")),
        sa.Column("created_at", sa.DateTime, nullable=False, server_default=sa.func.current_timestamp()),
        sa.Column("updated_at", sa.DateTime, nullable=False, server_default=sa.func.current_timestamp()),
        sa.UniqueConstraint("code", name="uk_role_code"),
        sa.UniqueConstraint("name", name="uk_role_name"),
    )
    perm_table = op.create_table(
        "sys_role_permissions",
        sa.Column("id", sa.BigInteger().with_variant(sa.Integer, "sqlite"), primary_key=True, autoincrement=True),
        sa.Column("role_id", sa.BigInteger, nullable=False, index=True),
        sa.Column("perm_key", sa.String(60), nullable=False),
        sa.Column("scope", sa.String(10), nullable=False, server_default="none"),
        sa.Column("created_at", sa.DateTime, nullable=False, server_default=sa.func.current_timestamp()),
        sa.Column("updated_at", sa.DateTime, nullable=False, server_default=sa.func.current_timestamp()),
        sa.UniqueConstraint("role_id", "perm_key", name="uk_role_perm"),
    )

    # sys_users.role 20 → 30（SQLite 不校验长度，但为跨库一致仍执行）
    with op.batch_alter_table("sys_users") as batch:
        batch.alter_column("role", type_=sa.String(30), existing_type=sa.String(20), nullable=False)

    conn = op.get_bind()
    for code, name, desc, locked, sort in _BUILTIN_ROLES:
        conn.execute(
            role_table.insert().values(
                code=code, name=name, description=desc,
                is_builtin=True, is_locked=bool(locked), is_active=True, sort=sort,
            )
        )
        role_id = conn.execute(sa.select(role_table.c.id).where(role_table.c.code == code)).scalar_one()
        conn.execute(
            perm_table.insert(),
            [
                {"role_id": role_id, "perm_key": k, "scope": v}
                for k, v in _ROLE_SNAPSHOT[code].items()
            ],
        )


def downgrade() -> None:
    op.drop_table("sys_role_permissions")
    op.drop_table("sys_roles")
    # 降级会丢弃自定义角色编码：若存在超过 20 字符的 role 值，需要先人工处理
    with op.batch_alter_table("sys_users") as batch:
        batch.alter_column("role", type_=sa.String(20), existing_type=sa.String(30), nullable=False)
