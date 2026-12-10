"""R14 团队关系：crm_team_requests + crm_notifications.ref_id

Revision ID: f1a2b3c4d5e6
Revises: e0f5b24a70c5
Create Date: 2026-10-19
"""
from alembic import op
import sqlalchemy as sa

revision = "f1a2b3c4d5e6"
down_revision = "e0f5b24a70c5"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "crm_team_requests",
        sa.Column("id", sa.BigInteger().with_variant(sa.Integer, "sqlite"), primary_key=True, autoincrement=True),
        sa.Column("kind", sa.String(10), nullable=False),
        sa.Column("manager_id", sa.BigInteger, nullable=False, index=True),
        sa.Column("sales_id", sa.BigInteger, nullable=False, index=True),
        sa.Column("status", sa.String(10), nullable=False, server_default="pending"),
        sa.Column("message", sa.String(200), nullable=True),
        sa.Column("resolved_at", sa.DateTime, nullable=True),
        sa.Column("resolved_by", sa.BigInteger, nullable=True),
        sa.Column("created_at", sa.DateTime, nullable=False, server_default=sa.func.current_timestamp()),
        sa.Column("updated_at", sa.DateTime, nullable=False, server_default=sa.func.current_timestamp()),
    )
    op.add_column("crm_notifications", sa.Column("ref_id", sa.BigInteger, nullable=True))


def downgrade() -> None:
    op.drop_column("crm_notifications", "ref_id")
    op.drop_table("crm_team_requests")
