"""R11 Base 对齐：订单多产品多对多 + 联系人多归属 + 跟进沟通对象多选 + 商机意向产品

Revision ID: a3f8c2e91d47
Revises: 5d672a7a5063
Create Date: 2026-10-10 00:30:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = 'a3f8c2e91d47'
down_revision: Union[str, Sequence[str], None] = '5d672a7a5063'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    # 订单-产品 多对多明细（订单「关联产品」多选，Base 对齐）
    op.create_table(
        'crm_order_products',
        sa.Column('id', sa.BigInteger().with_variant(sa.Integer(), 'sqlite'), autoincrement=True, nullable=False),
        sa.Column('order_id', sa.BigInteger(), nullable=False),
        sa.Column('product_id', sa.BigInteger(), nullable=False),
        sa.Column('quantity', sa.Integer(), nullable=False, server_default='1'),
        sa.Column('price', sa.Numeric(14, 2), nullable=True),
        sa.Column('created_at', sa.DateTime(), nullable=False, server_default=sa.text('CURRENT_TIMESTAMP')),
        sa.Column('updated_at', sa.DateTime(), nullable=False, server_default=sa.text('CURRENT_TIMESTAMP')),
        sa.PrimaryKeyConstraint('id'),
        sa.UniqueConstraint('order_id', 'product_id', name='uk_order_product'),
    )
    op.create_index('ix_crm_order_products_order_id', 'crm_order_products', ['order_id'])
    op.create_index('ix_crm_order_products_product_id', 'crm_order_products', ['product_id'])

    # 联系人 辅助归属（客户↔联系人 多对多轻量实现）
    op.add_column('crm_contacts', sa.Column('extra_customer_ids', sa.JSON(), nullable=True))
    # 跟进 沟通对象多选
    op.add_column('crm_activities', sa.Column('contact_ids', sa.JSON(), nullable=True))
    # 商机 意向产品多选（Base 商机类型）
    op.add_column('crm_opportunities', sa.Column('product_ids', sa.JSON(), nullable=True))


def downgrade() -> None:
    op.drop_column('crm_opportunities', 'product_ids')
    op.drop_column('crm_activities', 'contact_ids')
    op.drop_column('crm_contacts', 'extra_customer_ids')
    op.drop_index('ix_crm_order_products_product_id', table_name='crm_order_products')
    op.drop_index('ix_crm_order_products_order_id', table_name='crm_order_products')
    op.drop_table('crm_order_products')
