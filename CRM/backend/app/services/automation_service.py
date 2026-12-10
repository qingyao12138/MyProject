"""自动化规则管理 + 执行日志 + 通知（05 §5）。"""

from sqlalchemy import desc
from sqlalchemy.orm import Session

from app.core.errors import ForbiddenError, NotFoundError
from app.models.automation import CrmAutomationRule, CrmAutomationRun, CrmNotification
from app.models.sys import SysUser
from app.services.scoping import ROLE_ADMIN
from app.utils.times import iso_local

# 表 → 人话（触发器摘要用）
TABLE_LABEL = {
    "crm_orders": "订单",
    "crm_deliveries": "交付",
    "crm_opportunities": "机会",
    "crm_activities": "跟进",
    "crm_leads": "线索",
    "crm_customers": "客户",
    "sys_user_permissions": "用户权限",
}
FIELD_LABEL = {"status": "状态", "stage": "阶段", "owner_id": "负责人"}
TRIGGER_LABEL = {
    "field_changed": "字段变更",
    "record_created": "记录创建",
    "date_approaching": "日期临近",
    "no_followup": "超时未跟进",
    "record_updated": "记录更新",
}
# 常见状态/阶段码 → 中文（给非技术用户看的触发条件文案）
VALUE_LABEL = {
    # R19：订单状态码（draft/pending_pay/paid/completed/cancelled）已随状态机删除
    "unpaid": "未收款", "paid": "已收款",
    "won": "已赢单", "lost": "已输单",
    "initial_visit": "初访", "proposal": "方案", "quote": "报价", "negotiation": "谈判",
    "invalid": "已无效", "converted": "已转化",
}


def trigger_summary(trigger: dict) -> str:
    t = trigger.get("type", "")
    table = TABLE_LABEL.get(trigger.get("table", ""), trigger.get("table", ""))
    if t == "field_changed":
        field = FIELD_LABEL.get(trigger.get("field", ""), trigger.get("field", ""))
        value = VALUE_LABEL.get(str(trigger.get("to", "")), str(trigger.get("to", "")))
        return f"当【{table}】{field}变为【{value}】"
    if t == "record_created":
        return f"当【{table}】新建记录"
    if t == "date_approaching":
        return f"【{table}】日期前 {trigger.get('days_before', 0)} 天（每日扫描）"
    if t == "no_followup":
        return f"【{table}】超过 {trigger.get('days', 7)} 天无跟进记录（每日扫描）"
    if t == "record_updated":
        return f"当【{table}】发生变更"
    return TRIGGER_LABEL.get(t, t)


def action_summary(actions) -> str:
    if isinstance(actions, dict):
        actions = [actions]
    parts = []
    for a in actions:
        if a.get("type") == "create_record":
            parts.append(f"创建【{TABLE_LABEL.get(a.get('target', ''), a.get('target'))}】")
        elif a.get("type") == "create_activity":
            parts.append("创建跟进任务")
        elif a.get("type") == "notify":
            parts.append("发送通知")
    return " + ".join(parts) or "-"


def _to_out(rule: CrmAutomationRule) -> dict:
    return {
        "id": rule.id,
        "name": rule.name,
        "trigger": rule.trigger,
        "condition": rule.condition,
        "action": rule.action,
        "is_builtin": rule.is_builtin,
        "is_active": rule.is_active,
        "remark": rule.remark,
        "trigger_summary": trigger_summary(rule.trigger),
        "action_summary": action_summary(rule.action),
    }


def list_rules(db: Session) -> list[dict]:
    rules = db.query(CrmAutomationRule).order_by(CrmAutomationRule.id).all()
    return [_to_out(r) for r in rules]


def get_rule(db: Session, rule_id: int) -> CrmAutomationRule:
    rule = db.query(CrmAutomationRule).filter(CrmAutomationRule.id == rule_id).first()
    if not rule:
        raise NotFoundError("规则不存在")
    return rule


def toggle_rule(operator: SysUser, db: Session, rule_id: int, is_active: bool) -> dict:
    if operator.role != ROLE_ADMIN:
        raise ForbiddenError("无权操作自动化规则")
    rule = get_rule(db, rule_id)
    rule.is_active = is_active
    db.commit()
    return _to_out(rule)


# R14 定稿：规则的增/改/删接口已随前端建造器一并移除——规则由代码（seeds）管理，界面上仅保留启停开关。


def list_runs(
    db: Session, *, rule_id: int | None = None, status: str | None = None, page: int = 1, page_size: int = 20
) -> tuple[list[dict], int]:
    q = db.query(CrmAutomationRun)
    if rule_id:
        q = q.filter(CrmAutomationRun.rule_id == rule_id)
    if status:
        q = q.filter(CrmAutomationRun.status == status)
    total = q.count()
    rows = q.order_by(desc(CrmAutomationRun.id)).offset((page - 1) * page_size).limit(page_size).all()
    items = [
        {
            "id": r.id,
            "rule_id": r.rule_id,
            "trigger_table": r.trigger_table,
            "trigger_record_id": r.trigger_record_id,
            "status": r.status,
            "result": r.result,
            "idempotency_key": r.idempotency_key,
            "created_at": iso_local(r.created_at),
        }
        for r in rows
    ]
    return items, total


# ---- 通知 ----


def list_notifications(
    db: Session, user: SysUser, *, unread_only: bool = False, page: int = 1, page_size: int = 20
) -> tuple[list[CrmNotification], int, int]:
    q = db.query(CrmNotification).filter(CrmNotification.user_id == user.id)
    if unread_only:
        q = q.filter(CrmNotification.is_read.is_(False))
    total = q.count()
    unread = (
        db.query(CrmNotification)
        .filter(CrmNotification.user_id == user.id, CrmNotification.is_read.is_(False))
        .count()
    )
    rows = q.order_by(desc(CrmNotification.id)).offset((page - 1) * page_size).limit(page_size).all()
    return rows, total, unread


def mark_read(db: Session, user: SysUser, ids: list[int] | None = None) -> int:
    """已读标记（黑盒 BUG-9）：ids 非空精确标记，缺省/空数组=全部已读。"""
    q = db.query(CrmNotification).filter(
        CrmNotification.user_id == user.id, CrmNotification.is_read.is_(False)
    )
    if ids:
        q = q.filter(CrmNotification.id.in_(ids))
    count = q.update({"is_read": True})
    db.commit()
    return count

