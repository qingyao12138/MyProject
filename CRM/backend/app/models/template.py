"""动作模板与单据编号规则（02 文档 §3.9/§3.10）。"""

from sqlalchemy import JSON, BigInteger, Boolean, Integer, String, Text
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmActionTemplate(Base, TimestampMixin):
    __tablename__ = "crm_action_templates"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    atype: Mapped[str | None] = mapped_column(String(30), nullable=True)  # 字典 action_type
    applicable_stage: Mapped[str | None] = mapped_column(String(30), nullable=True)  # 字典 opp_stage
    content_template: Mapped[str] = mapped_column(Text, nullable=False)
    channels: Mapped[list | None] = mapped_column(JSON, nullable=True)  # ["phone","wechat"]
    trigger_cond: Mapped[str | None] = mapped_column(String(300), nullable=True)
    use_count: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    owner_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)


class CrmDocNumberRule(Base):
    __tablename__ = "crm_doc_number_rules"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    doc_type: Mapped[str] = mapped_column(String(30), nullable=False, unique=True)  # order/delivery
    prefix: Mapped[str] = mapped_column(String(10), nullable=False)  # HTBZ / JF
    date_format: Mapped[str] = mapped_column(String(20), nullable=False, default="%Y%m%d")
    seq_start: Mapped[int] = mapped_column(Integer, nullable=False, default=1)
    current_seq: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    current_period: Mapped[str] = mapped_column(String(20), nullable=False, default="")
    reset_rule: Mapped[str] = mapped_column(String(10), nullable=False, default="none")  # none/year/month/day
    enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    remark: Mapped[str | None] = mapped_column(String(200), nullable=True)
