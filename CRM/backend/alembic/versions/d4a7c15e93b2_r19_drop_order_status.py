"""R19 删除订单状态字段（草稿/待支付/已支付/已完成/已取消 五档状态机整体下线）

Revision ID: d4a7c15e93b2
Revises: c2b9e14f7a30
Create Date: 2026-10-28

背景：本系统卖的是服务，"订单走到哪一步"没有业务意义——真正要回答的只有
「钱收没收」。原先的状态机（draft → pending_pay → paid → completed，另有 cancelled）
带来的副作用是：新建订单永远是「草稿」，用户看到 `草稿 （支付方式 ）` 这种
无意义展示；同时「待支付 / 完成订单 / 取消订单」三个动作还要额外占一行按钮。

本轮把 `crm_orders.status` 整列删除，改由既有的
`pay_status`(unpaid/paid) + `paid_at` + `pay_method` 表达收款事实；
`/orders/{id}/pending-pay`、`/orders/{id}/complete`、`/orders/{id}/cancel` 三个
接口一并移除（支付仍走 `/orders/{id}/pay`，不可回退）。

删除前数据：crm_orders 共 2 行，status 全为 draft、pay_status 全为 unpaid，
删列不丢信息。downgrade 按 pay_status 反推（paid→paid，其余→draft）。
"""

from alembic import op
import sqlalchemy as sa

revision = "d4a7c15e93b2"
down_revision = "c2b9e14f7a30"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("crm_orders") as batch:
        batch.drop_column("status")


def downgrade() -> None:
    with op.batch_alter_table("crm_orders") as batch:
        batch.add_column(
            sa.Column("status", sa.String(length=20), nullable=False, server_default="draft")
        )
    # 只能反推：已收款→paid，未收款→draft（pending_pay/completed/cancelled 无法还原）
    op.execute(
        "update crm_orders set status = case when pay_status = 'paid' then 'paid' else 'draft' end"
    )
