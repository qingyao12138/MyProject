"""R13 指定人员范围

Revision ID: e0f5b24a70c5
Revises: d9e4a13f69b4
Create Date: 2026-10-15
"""
from alembic import op
import sqlalchemy as sa

revision = "e0f5b24a70c5"
down_revision = "d9e4a13f69b4"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "sys_user_scope_users",
        sa.Column("id", sa.BigInteger().with_variant(sa.Integer, "sqlite"), primary_key=True, autoincrement=True),
        sa.Column("user_id", sa.BigInteger, nullable=False, index=True),
        sa.Column("target_user_id", sa.BigInteger, nullable=False),
        sa.Column("created_at", sa.DateTime, nullable=False, server_default=sa.text("CURRENT_TIMESTAMP")),
        sa.Column("updated_at", sa.DateTime, nullable=False, server_default=sa.text("CURRENT_TIMESTAMP")),
    )


def downgrade() -> None:
    op.drop_table("sys_user_scope_users")
