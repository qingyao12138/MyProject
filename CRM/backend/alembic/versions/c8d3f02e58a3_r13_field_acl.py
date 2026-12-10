"""R13 权限二期：sys_user_field_acls

Revision ID: c8d3f02e58a3
Revises: b7c2e91d47f2
Create Date: 2026-10-15

"""
from alembic import op
import sqlalchemy as sa

revision = "c8d3f02e58a3"
down_revision = "b7c2e91d47f2"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "sys_user_field_acls",
        sa.Column("id", sa.BigInteger().with_variant(sa.Integer, "sqlite"), primary_key=True, autoincrement=True),
        sa.Column("user_id", sa.BigInteger, nullable=False, index=True),
        sa.Column("table_name", sa.String(30), nullable=False),
        sa.Column("field_name", sa.String(40), nullable=False),
        sa.Column("mode", sa.String(10), nullable=False, server_default="edit"),
        sa.Column("created_at", sa.DateTime, nullable=False, server_default=sa.text("CURRENT_TIMESTAMP")),
        sa.Column("updated_at", sa.DateTime, nullable=False, server_default=sa.text("CURRENT_TIMESTAMP")),
    )


def downgrade() -> None:
    op.drop_table("sys_user_field_acls")
