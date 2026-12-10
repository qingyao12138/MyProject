"""R13 团队范围：sys_users +manager_id/scope_preference

Revision ID: d9e4a13f69b4
Revises: c8d3f02e58a3
Create Date: 2026-10-15
"""
from alembic import op
import sqlalchemy as sa

revision = "d9e4a13f69b4"
down_revision = "c8d3f02e58a3"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column("sys_users", sa.Column("manager_id", sa.BigInteger, nullable=True))
    op.add_column("sys_users", sa.Column("scope_preference", sa.String(10), nullable=True))


def downgrade() -> None:
    op.drop_column("sys_users", "scope_preference")
    op.drop_column("sys_users", "manager_id")
