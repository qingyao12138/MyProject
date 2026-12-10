"""事件总线（05 §3）：触发器匹配 → 幂等校验 → 条件匹配 → 动作执行（同事务）。

- 幂等键 `rule_id:table:record_id:语义标记`，crm_automation_runs 唯一索引兜底；
- 失败随业务事务回滚（支付标记与交单同生共死，05 §3.2），
  回滚后由 emit_or_rollback 独立事务落库失败日志，供执行日志页重放；
- date_approaching 型由 scheduler 驱动（§3.3）。
"""

from dataclasses import dataclass, field as dataclass_field
from typing import Any

from sqlalchemy.orm import Session

from app.automation import dsl
from app.core.errors import AppError
from app.models.automation import CrmAutomationRule, CrmAutomationRun


class AutomationError(AppError):
    status_code = 500
    code = "AUTOMATION_ERROR"

    def __init__(self, message: str, failed_runs: list[dict] | None = None):
        super().__init__(message)
        self.failed_runs = failed_runs or []


@dataclass
class DomainEvent:
    type: str  # field_changed / record_created / date_approaching
    table: str
    record_id: int
    changed_field: str | None = None
    old_value: Any = None
    new_value: Any = None
    record: Any = None
    semantic: str = ""
    extras: dict = dataclass_field(default_factory=dict)


def idempotency_key(rule: CrmAutomationRule, event: DomainEvent) -> str:
    semantic = event.semantic or (
        str(event.new_value) if event.type == "field_changed" else "created"
    )
    return f"{rule.id}:{event.table}:{event.record_id}:{semantic}"


def _run_exists(db: Session, key: str) -> bool:
    return db.query(CrmAutomationRun).filter(CrmAutomationRun.idempotency_key == key).first() is not None


def _log_run(db: Session, rule: CrmAutomationRule, event: DomainEvent, key: str,
             status: str, result: dict | None = None) -> None:
    db.add(
        CrmAutomationRun(
            rule_id=rule.id,
            trigger_table=event.table,
            trigger_record_id=event.record_id,
            idempotency_key=key,
            status=status,
            result=result,
        )
    )
    db.flush()


def trigger_matches(trigger: dict, event: DomainEvent) -> bool:
    t = trigger.get("type")
    if t == "field_changed":
        return (
            event.type == "field_changed"
            and trigger.get("table") == event.table
            and trigger.get("field") == event.changed_field
            and trigger.get("to") == event.new_value
        )
    if t == "record_created":
        return event.type == "record_created" and trigger.get("table") == event.table
    if t == "record_updated":
        # R14：记录被更新（如管理员调整某用户权限）
        return event.type == "record_updated" and trigger.get("table") == event.table
    return False  # date_approaching / no_followup 由 scheduler 直接喂事件


def run_rule(db: Session, rule: CrmAutomationRule, event: DomainEvent) -> dict:
    """单条规则执行：幂等 → 条件 → 动作。失败抛 AutomationError（携带待落库日志）。"""
    # 先取标量：失败路径不再触碰 ORM 属性（session 中毒时懒加载会二次炸）
    rule_id, rule_name = rule.id, rule.name
    key = idempotency_key(rule, event)
    if _run_exists(db, key):
        return {"rule": rule_name, "rule_id": rule_id, "status": "skipped", "result": {"reason": "幂等命中"}}

    if not dsl.match_condition(rule.condition, event.record):
        _log_run(db, rule, event, key, "skipped", {"reason": "条件不匹配"})
        return {"rule": rule_name, "rule_id": rule_id, "status": "skipped", "result": {"reason": "条件不匹配"}}

    try:
        from types import SimpleNamespace

        summary, nested = dsl.execute_actions(
            db, rule.action,
            {
                "record": event.record,
                "_rule_id": rule_id,
                "_event_table": event.table,
                # R14：事件附加信息（如权限变更明细），供动作模板 ${extra.xxx} 引用
                "extra": SimpleNamespace(**event.extras) if event.extras else None,
            },
            chain=lambda **kw: emit(db, DomainEvent(**kw)),
        )
        _log_run(db, rule, event, key, "success", summary)
        return {"rule": rule_name, "rule_id": rule_id, "status": "success",
                "result": summary, "nested_runs": nested}
    except AutomationError as e:
        e.failed_runs.append(_failed_payload(rule_id, event, key, str(e)))
        raise
    except Exception as e:
        raise AutomationError(
            f"自动化规则「{rule_name}」执行失败：{e}",
            failed_runs=[_failed_payload(rule_id, event, key, str(e))],
        ) from e


def _failed_payload(rule_id: int, event: DomainEvent, key: str, error: str) -> dict:
    return {
        "rule_id": rule_id,
        "trigger_table": event.table,
        "trigger_record_id": event.record_id,
        "idempotency_key": key,
        "status": "failed",
        "result": {"error": error[:480]},
    }


def emit(db: Session, event: DomainEvent, depth: int = 0) -> list[dict]:
    """派发事件给启用规则（service 显式动作端点/创建流程调用）。"""
    if depth > 3:
        return []
    rules = db.query(CrmAutomationRule).filter(CrmAutomationRule.is_active.is_(True)).all()
    runs: list[dict] = []
    for rule in rules:
        if trigger_matches(rule.trigger, event):
            result = run_rule(db, rule, event)
            runs.append(result)
            # 嵌套执行（R1→R2 串联）并入顶层，调用方看全量执行记录
            runs.extend(result.pop("nested_runs", []))
    return runs


def emit_or_rollback(db: Session, event: DomainEvent) -> list[dict]:
    """emit 包装：自动化失败时业务事务整体回滚，随后独立事务落库失败日志（05 §5 可追溯）。"""
    try:
        return emit(db, event)
    except AutomationError as e:
        db.rollback()  # 业务事务整体回滚（支付标记与交单同生共死）
        for payload in e.failed_runs:
            db.add(CrmAutomationRun(**payload))
        db.commit()  # 新事务：失败日志独立落库，供执行日志页追溯
        raise


def emit_safe(db: Session, event: DomainEvent) -> list[dict]:
    """R14 埋点专用：业务已提交后派发事件并提交事件产物；自动化失败只记日志、绝不影响业务结果。"""
    try:
        runs = emit_or_rollback(db, event)
        db.commit()  # 埋点在业务 commit 之后执行，事件产生的通知/日志须自行提交
        return runs
    except Exception:
        try:
            db.rollback()
        except Exception:
            pass
        return []
