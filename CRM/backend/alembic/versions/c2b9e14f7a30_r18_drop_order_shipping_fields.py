"""R18 删除订单的物流四字段（卖服务不发货，不需要收件人/地址/物流单号）

Revision ID: c2b9e14f7a30
Revises: b8d5f03a71c9
Create Date: 2026-10-28

背景：本系统卖的是服务（开荒/复购等），没有实物发货环节。订单表里的
`sender_info`（发件人）、`receiver_info`（收件人）、`alt_address`（备用地址）、
`tracking_no`（物流单号）四个字段从建库起就没有任何界面入口，属于飞书 Base
原表的遗留列；本轮整体删除，避免文档/字段级权限/审计里继续出现"物流"字样。

删除前已确认数据为空：`select count(*) from crm_orders` 共 2 行，四列非空计数均为 0。
"""

from alembic import op
import sqlalchemy as sa

revision = "c2b9e14f7a30"
down_revision = "b8d5f03a71c9"
branch_labels = None
depends_on = None

_COLUMNS = ("sender_info", "receiver_info", "alt_address", "tracking_no")


def upgrade() -> None:
    with op.batch_alter_table("crm_orders") as batch:
        for name in _COLUMNS:
            batch.drop_column(name)


def downgrade() -> None:
    with op.batch_alter_table("crm_orders") as batch:
        batch.add_column(sa.Column("sender_info", sa.String(length=300), nullable=True))
        batch.add_column(sa.Column("receiver_info", sa.String(length=300), nullable=True))
        batch.add_column(sa.Column("alt_address", sa.String(length=300), nullable=True))
        batch.add_column(sa.Column("tracking_no", sa.String(length=64), nullable=True))
