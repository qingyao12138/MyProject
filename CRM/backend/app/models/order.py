"""订单与交付（02 文档 §3.7/§3.8）。交付合并飞书「交单+交付」。

R11 Base 对齐（四阶段重构）：
- 订单↔产品 多对多：crm_order_products 明细表（product_id 保留为主产品，兼容存量与统计主干）；
- 商机.商机类型 = 意向产品多选（crm_opportunities.product_ids）；
- 交付人支持多选（collaborators 语义即「交付人」，owner=接单人）。
"""

from datetime import date, datetime

from sqlalchemy import JSON, BigInteger, Boolean, Date, DateTime, Integer, Numeric, String, Text, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmOrder(Base, TimestampMixin):
    __tablename__ = "crm_orders"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    order_no: Mapped[str] = mapped_column(String(40), nullable=False, unique=True)  # 编号引擎生成
    opportunity_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    customer_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    contact_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    product_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    quantity: Mapped[int] = mapped_column(Integer, nullable=False, default=1)
    amount_before: Mapped[float] = mapped_column(Numeric(14, 2), nullable=False, default=0)
    amount_after: Mapped[float] = mapped_column(Numeric(14, 2), nullable=False, default=0)
    order_date: Mapped[date] = mapped_column(Date, nullable=False)
    # R19：订单状态字段（草稿/待支付/已支付/已完成/已取消）已整体删除——
    # 卖服务只有「收没收钱」一件事，改由 pay_status(unpaid/paid) 表达。
    # R20：支付方式（银行转账/微信/支付宝/现金）也已删除——不做渠道统计，只看收没收钱。
    pay_status: Mapped[str] = mapped_column(String(20), nullable=False, default="unpaid")
    paid_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True)
    # R18：发件人/收件人/备用地址/物流单号四个字段已删除——本系统卖服务，不发货
    # R10 Base 对齐：合同/收款/待收三口径（待收=合同−收款，动态计算不落库）
    contract_amount: Mapped[float] = mapped_column(Numeric(14, 2), nullable=False, default=0)  # 合同总额
    received_amount: Mapped[float] = mapped_column(Numeric(14, 2), nullable=False, default=0)  # 收款金额
    owner_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    collaborators: Mapped[list | None] = mapped_column(JSON, nullable=True)  # [uid,...]
    remark: Mapped[str | None] = mapped_column(Text, nullable=True)
    contract_file: Mapped[str | None] = mapped_column(String(255), nullable=True)  # R13 合同附件（uploads 文件名）
    won_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True)  # R13 赢单日期（新建订单手填/商机带出）
    created_by: Mapped[int] = mapped_column(BigInteger, nullable=False)


class CrmOrderProduct(Base, TimestampMixin):
    """订单-产品 多对多明细（R11 Base 对齐：订单「关联产品」多选）。

    crm_orders.product_id 保留为主产品（首个/兼容存量）；本表承载全量采购明细，
    库存扣减按本表逐产品执行。
    """

    __tablename__ = "crm_order_products"
    __table_args__ = (UniqueConstraint("order_id", "product_id", name="uk_order_product"),)

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    order_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    product_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    quantity: Mapped[int] = mapped_column(Integer, nullable=False, default=1)
    price: Mapped[float | None] = mapped_column(Numeric(14, 2), nullable=True)  # 成交单价快照，空=按产品售价


class CrmDelivery(Base, TimestampMixin):
    __tablename__ = "crm_deliveries"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    delivery_no: Mapped[str] = mapped_column(String(40), nullable=False, unique=True)
    order_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    customer_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)  # 冗余自订单
    contact_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    product_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    quantity: Mapped[int] = mapped_column(Integer, nullable=False)
    deliver_date: Mapped[date | None] = mapped_column(Date, nullable=True, index=True)
    status: Mapped[str] = mapped_column(String(20), nullable=False, default="pending")
    # pending/delivering/delivered/cancelled
    # R10 Base 对齐：10 段交付阶段（字典 delivery_stage，默认 waiting 等待分配，人工推进）
    stage: Mapped[str] = mapped_column(String(20), nullable=False, default="waiting", server_default="waiting")
    submitter_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)  # 提单人（=订单创建人，创建时带入）
    submit_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True)  # 提单日期（=订单创建时间）
    accepted_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True)  # 接单日期（开始交付时补填）
    category: Mapped[str] = mapped_column(String(20), nullable=False)  # pioneer/repurchase，创建时自动判定
    is_auto: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    owner_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    collaborators: Mapped[list | None] = mapped_column(JSON, nullable=True)
    remark: Mapped[str | None] = mapped_column(Text, nullable=True)
