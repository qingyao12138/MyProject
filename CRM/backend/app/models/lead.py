"""线索（飞书「拓单」），02 文档 §3.1。"""

from sqlalchemy import BigInteger, Integer, String
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmLead(Base, TimestampMixin):
    __tablename__ = "crm_leads"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    source: Mapped[str | None] = mapped_column(String(60), nullable=True)  # 字典 lead_source
    status: Mapped[str] = mapped_column(String(20), nullable=False, default="new")  # new/working/converted/invalid
    phone: Mapped[str | None] = mapped_column(String(30), nullable=True)
    wechat: Mapped[str | None] = mapped_column(String(64), nullable=True)  # R11：界面弃用（列保留兼容）
    customer_type: Mapped[str | None] = mapped_column(String(10), nullable=True)  # company/personal
    # R11：对齐客户建档信息——线索阶段即可预填，转化时带入客户
    main_business: Mapped[str | None] = mapped_column(String(200), nullable=True)  # 主营业务
    website: Mapped[str | None] = mapped_column(String(500), nullable=True)  # 官方网址
    address: Mapped[str | None] = mapped_column(String(300), nullable=True)  # 经营地址
    remark: Mapped[str | None] = mapped_column(String(500), nullable=True)
    converted_customer_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    converted_contact_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    owner_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    created_by: Mapped[int] = mapped_column(BigInteger, nullable=False)
