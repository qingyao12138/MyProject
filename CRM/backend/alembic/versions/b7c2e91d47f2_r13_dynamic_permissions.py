"""R13 动态权限：sys_user_permissions（个人权限点覆盖角色模板）

Revision ID: b7c2e91d47f2
Revises: a3f8c2e91d47
Create Date: 2026-10-14

"""
from alembic import op
import sqlalchemy as sa

revision = "b7c2e91d47f2"
down_revision = "a3f8c2e91d47"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "sys_user_permissions",
        sa.Column("id", sa.BigInteger().with_variant(sa.Integer, "sqlite"), primary_key=True, autoincrement=True),
        sa.Column("user_id", sa.BigInteger, nullable=False, index=True),
        sa.Column("perm_key", sa.String(60), nullable=False),
        sa.Column("scope", sa.String(10), nullable=False, server_default="none"),
        sa.Column("created_at", sa.DateTime, nullable=False, server_default=sa.text("CURRENT_TIMESTAMP")),
        sa.Column("updated_at", sa.DateTime, nullable=False, server_default=sa.text("CURRENT_TIMESTAMP")),
    )


def downgrade() -> None:
    op.drop_table("sys_user_permissions")
