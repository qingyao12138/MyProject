"""自动化规则 / 执行日志 / 站内通知（02 文档 §3.11）。"""

from datetime import datetime

from sqlalchemy import BigInteger, Boolean, DateTime, Integer, JSON, String
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmAutomationRule(Base, TimestampMixin):
    __tablename__ = "crm_automation_rules"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(100), nullable=False)
    trigger: Mapped[dict] = mapped_column(JSON, nullable=False)  # 触发器 DSL（05 文档）
    condition: Mapped[dict | None] = mapped_column(JSON, nullable=True)
    action: Mapped[dict | list] = mapped_column(JSON, nullable=False)
    is_builtin: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    remark: Mapped[str | None] = mapped_column(String(300), nullable=True)


class CrmAutomationRun(Base):
    __tablename__ = "crm_automation_runs"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    rule_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    trigger_table: Mapped[str] = mapped_column(String(40), nullable=False)
    trigger_record_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    idempotency_key: Mapped[str] = mapped_column(String(120), nullable=False, unique=True)
    status: Mapped[str] = mapped_column(String(10), nullable=False)  # success/failed/skipped
    result: Mapped[dict | None] = mapped_column(JSON, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)


class CrmNotification(Base):
    __tablename__ = "crm_notifications"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    user_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    ntype: Mapped[str] = mapped_column(String(30), nullable=False)  # activity_due/delivery_due/automation/assign
    title: Mapped[str] = mapped_column(String(200), nullable=False)
    body: Mapped[str | None] = mapped_column(String(500), nullable=True)
    link: Mapped[str | None] = mapped_column(String(200), nullable=True)
    ref_id: Mapped[int | None] = mapped_column(BigInteger, nullable=True)  # R14：关联业务记录（团队申请 id 等）
    is_read: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    created_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)


class CrmScheduledAction(Base):
    """延时动作（05 §6 预留的 scheduled_action，P5 落地）。

    规则触发时登记「N 天后检查 → 条件成立则执行动作」；到期由调度器扫描，
    幂等键唯一（同一源记录同一规则只登记一次）。
    """

    __tablename__ = "crm_scheduled_actions"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    rule_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    source_table: Mapped[str] = mapped_column(String(40), nullable=False)
    source_record_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    idempotency_key: Mapped[str] = mapped_column(String(120), nullable=False, unique=True)
    due_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, index=True)
    check: Mapped[dict | None] = mapped_column(JSON, nullable=True)  # 到期时的条件 DSL
    action: Mapped[dict | list] = mapped_column(JSON, nullable=False)  # 条件成立时执行
    status: Mapped[str] = mapped_column(String(10), nullable=False, default="pending")  # pending/done/skipped/failed
    result: Mapped[dict | None] = mapped_column(JSON, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)
    updated_at: Mapped[datetime] = mapped_column(DateTime, nullable=False, default=datetime.now)
