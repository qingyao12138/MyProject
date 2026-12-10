"""机会（合并跟单+商机库+赢单）与跟进记录（02 文档 §3.4/§3.5）。"""

from datetime import date, datetime

from sqlalchemy import JSON, BigInteger, Boolean, Date, DateTime, Integer, Numeric, String, Text
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmOpportunity(Base, TimestampMixin):
    __tablename__ = "crm_opportunities"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    customer_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    contact_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    stage: Mapped[str] = mapped_column(String(30), nullable=False, default="initial_visit")  # 字典 opp_stage
    status: Mapped[str] = mapped_column(String(10), nullable=False, default="open")  # open/won/lost
    amount: Mapped[float] = mapped_column(Numeric(14, 2), nullable=False, default=0)
    win_rate: Mapped[int | None] = mapped_column(Integer, nullable=True)  # 0-100
    expected_date: Mapped[str | None] = mapped_column(Date, nullable=True)
    next_action: Mapped[str | None] = mapped_column(String(300), nullable=True)
    lost_reason: Mapped[str | None] = mapped_column(String(300), nullable=True)
    competitors: Mapped[str | None] = mapped_column(String(200), nullable=True)
    # R11 Base 对齐：商机类型 = 意向产品多选（Base 商机库.商机类型 单向关联产品库可多选）
    product_ids: Mapped[list | None] = mapped_column(JSON, nullable=True)
    priority: Mapped[str | None] = mapped_column(String(10), nullable=True)  # R13 优先程度（high/medium/low）
    remark: Mapped[str | None] = mapped_column(Text, nullable=True)
    won_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True)
    actual_amount: Mapped[float | None] = mapped_column(Numeric(14, 2), nullable=True)  # R13 实际成交金额（手动/补录）
    actual_date: Mapped[date | None] = mapped_column(Date, nullable=True)  # R13 实际成交日期
    owner_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    created_by: Mapped[int] = mapped_column(BigInteger, nullable=False)


class CrmActivity(Base):
    """跟进记录（不可修改，写错删了重记）。
    R10 Base 对齐：18 项推进清单（checklist）+ 六维评级 + 派生双评分（progress/quality）
    + 转商机闸门命中标记（gate_hit，供自动化 R5 条件匹配）。
    """

    __tablename__ = "crm_activities"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    subject: Mapped[str | None] = mapped_column(String(200), nullable=True)
    method: Mapped[str] = mapped_column(String(30), nullable=False)  # 字典 touch_method
    content: Mapped[str] = mapped_column(Text, nullable=False)
    checklist: Mapped[list | None] = mapped_column(JSON, nullable=True)  # 字典 comm_checklist 勾选项码，如 ["i1","i15"]
    # 六维评级（Base 三档，存档位字母 A/B/C）
    rating_urgency: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 需求紧迫度
    rating_funding: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 资金敏感度
    rating_decision: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 决策精准度
    rating_company: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 公司认可度
    rating_product: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 产品认可度
    rating_personal: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 个人认可度
    progress: Mapped[int] = mapped_column(Integer, nullable=False, default=0)  # 派生：勾选数（Base「跟单进度/20」）
    quality: Mapped[str | None] = mapped_column(String(1), nullable=True)  # 派生：A/B/C（Base「跟单质量」）
    gate_hit: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)  # 闸门：勾到设计方案/质量A/进度>12
    strategy: Mapped[str | None] = mapped_column(String(500), nullable=True)  # 应对策略（Base 对齐）
    next_step: Mapped[str | None] = mapped_column(String(500), nullable=True)  # 下一步工作（Base 对齐）
    occurred_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)
    next_at: Mapped[datetime | None] = mapped_column(DateTime, nullable=True, index=True)
    customer_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True, index=True)
    # R11 Base 对齐：沟通对象多选（Base 跟进.沟通对象 关联联系人可多选）；contact_id 保留为主对象
    contact_ids: Mapped[list | None] = mapped_column(JSON, nullable=True)
    contact_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    opportunity_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True, index=True)
    template_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    owner_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    created_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)
    updated_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)  # Base 跟进表「修改日期」列
