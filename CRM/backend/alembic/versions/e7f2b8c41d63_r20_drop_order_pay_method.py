"""R20 删除订单支付方式字段（银行转账/微信/支付宝/现金 整个概念下线）

Revision ID: e7f2b8c41d63
Revises: d4a7c15e93b2
Create Date: 2026-10-28

背景：R19 已经把订单状态机删掉，只剩「收没收钱」一件事。剩下的 `pay_method`
（收款渠道）同样是财务口径的负担——实际使用中没人按渠道统计，新建订单还要
先选一个"意向渠道"、标记支付时又强制再选一次，两个地方填同一件事，纯属添乱。

本轮把 `crm_orders.pay_method` 整列删除：
- 标记支付 `/orders/{id}/pay` 不再要求 `pay_method`，只记 `pay_status` + `paid_at`；
- `sys_dict_options` 里的 `pay_method` 字典项一并清理（含设置页展示）；
- `sys_user_field_acls` 里针对该字段的权限配置一并清理
  （否则设置页会残留一条指向不存在字段的规则）。

删除前数据：crm_orders 共 2 行，pay_method 均为 NULL，删列不丢信息。
downgrade 恢复列（NULL）+ 恢复字典项，但已被清掉的字段权限配置不还原。
"""

from alembic import op
import sqlalchemy as sa

revision = "e7f2b8c41d63"
down_revision = "d4a7c15e93b2"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("crm_orders") as batch:
        batch.drop_column("pay_method")
    op.execute("delete from sys_dict_options where dict_type = 'pay_method'")
    op.execute(
        "delete from sys_user_field_acls where table_name = 'orders' and field_name = 'pay_method'"
    )


def downgrade() -> None:
    with op.batch_alter_table("crm_orders") as batch:
        batch.add_column(sa.Column("pay_method", sa.String(length=30), nullable=True))
    for i, (value, label) in enumerate(
        [("bank_transfer", "对公转账"), ("wechat", "微信"), ("alipay", "支付宝"),
         ("cash", "现金"), ("other", "其他")]
    ):
        op.execute(
            "insert into sys_dict_options (dict_type, value, label, sort, is_active) "
            f"values ('pay_method', '{value}', '{label}', {i}, 1)"
        )
