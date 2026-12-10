"""单据编号引擎（02 §3.10 / 05 §6.2）。

取号永远在服务端（03 §5.2）：`SELECT ... FOR UPDATE` 行锁 + 周期归零，保证并发不重号。
编号格式：`{prefix}{date_part}-{seq:03d}`，如 HTBZ20260928-001（03 §4.2）。
"""

from datetime import date

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError
from app.models.template import CrmDocNumberRule


def _period_of(today: date, reset_rule: str) -> str:
    """reset_rule → 周期标记；周期变化即归零。none 表示永不重置。"""
    if reset_rule == "year":
        return today.strftime("%Y")
    if reset_rule == "month":
        return today.strftime("%Y%m")
    if reset_rule == "day":
        return today.strftime("%Y%m%d")
    return ""  # none


def next_doc_no(db: Session, doc_type: str, today: date | None = None) -> str:
    """生成下一个单据号（并发安全）。"""
    today = today or date.today()
    rule = (
        db.query(CrmDocNumberRule)
        .filter(CrmDocNumberRule.doc_type == doc_type)
        .with_for_update()
        .first()
    )
    if not rule or not rule.enabled:
        raise BadRequestError(f"单据类型 {doc_type} 未配置编号规则或已停用")

    period = _period_of(today, rule.reset_rule)
    if rule.current_period != period:
        rule.current_seq = rule.seq_start - 1
        rule.current_period = period
    rule.current_seq += 1

    date_part = today.strftime(rule.date_format or "%Y%m%d")
    return f"{rule.prefix}{date_part}-{rule.current_seq:03d}"


def preview_doc_no(db: Session, doc_type: str, today: date | None = None) -> str:
    """下一个编号的预览（不落库、不占号，设置页保存前示例用）。"""
    today = today or date.today()
    rule = db.query(CrmDocNumberRule).filter(CrmDocNumberRule.doc_type == doc_type).first()
    if not rule:
        raise BadRequestError(f"单据类型 {doc_type} 未配置编号规则")
    period = _period_of(today, rule.reset_rule)
    seq = rule.seq_start if rule.current_period != period else rule.current_seq + 1
    date_part = today.strftime(rule.date_format or "%Y%m%d")
    return f"{rule.prefix}{date_part}-{seq:03d}"
