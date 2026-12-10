"""定时扫描（05 §3.3）：date_approaching 型规则 + 跟进到期扫描。每日 08:30（可配）。

幂等键含日期（如 `3:crm_deliveries:7:2026-10-03`），保证每天最多提醒一次。
"""

from datetime import date, datetime, time, timedelta

from sqlalchemy.orm import Session

from app.automation.event_bus import DomainEvent, run_rule
from app.models.automation import CrmAutomationRule
from app.models.opportunity import CrmActivity
from app.models.order import CrmDelivery


def _scan_rule_records(db: Session, rule: CrmAutomationRule, today: date) -> list:
    """按触发器配置扫出命中记录。"""
    trigger = rule.trigger
    table = trigger.get("table")
    days_before = int(trigger.get("days_before") or 0)
    horizon = today + timedelta(days=days_before)

    if table == "crm_deliveries":
        q = db.query(CrmDelivery).filter(
            CrmDelivery.deliver_date.isnot(None),
            CrmDelivery.deliver_date <= horizon,
        )
        flt = trigger.get("filter") or {}
        if "status" in flt:
            q = q.filter(CrmDelivery.status.in_(flt["status"]))
        return q.all()
    if table == "crm_activities":
        q = db.query(CrmActivity).filter(
            CrmActivity.next_at.isnot(None),
            CrmActivity.next_at <= datetime.combine(horizon, time.max),
        )
        return q.all()
    return []


def run_date_approaching(db: Session, today: date | None = None) -> list[dict]:
    """执行所有启用的 date_approaching 规则（R4 交付临期提醒等）。"""
    today = today or date.today()
    rules = [
        r
        for r in db.query(CrmAutomationRule).filter(CrmAutomationRule.is_active.is_(True)).all()
        if (r.trigger or {}).get("type") == "date_approaching"
    ]
    runs: list[dict] = []
    for rule in rules:
        for record in _scan_rule_records(db, rule, today):
            event = DomainEvent(
                type="date_approaching",
                table=rule.trigger.get("table"),
                record_id=record.id,
                record=record,
                semantic=today.isoformat(),  # 幂等键含日期 → 每天最多一次
            )
            try:
                runs.append(run_rule(db, rule, event))
            except Exception as e:  # 扫描失败只记日志，次日自然重试（05 §3.2）
                runs.append({"rule": rule.name, "status": "failed", "result": {"error": str(e)[:200]}})
    db.commit()
    return runs


def scan_due_activities(db: Session, today: date | None = None) -> int:
    """跟进到期扫描（05 §3.3 同场任务）：next_at <= 今日的跟进生成站内通知。

    幂等：同一跟进同一天只提醒一次（通知表查重）。
    """
    from app.models.automation import CrmNotification

    today = today or date.today()
    horizon = datetime.combine(today, time.max)
    due = (
        db.query(CrmActivity)
        .filter(CrmActivity.next_at.isnot(None), CrmActivity.next_at <= horizon)
        .all()
    )
    created = 0
    for act in due:
        key = f"activity_due:{act.id}:{today.isoformat()}"
        exists = (
            db.query(CrmNotification)
            .filter(
                CrmNotification.user_id == act.owner_id,
                CrmNotification.ntype == "activity_due",
                CrmNotification.link == key,
            )
            .first()
        )
        if exists:
            continue
        db.add(
            CrmNotification(
                user_id=act.owner_id,
                ntype="activity_due",
                title=f"跟进到期：{act.subject or act.method}（{act.content[:40]}）",
                body=f"计划时间 {act.next_at.strftime('%m-%d %H:%M')}",
                link=key,
                is_read=False,
                created_at=datetime.now(),
            )
        )
        created += 1
    db.commit()
    return created


def run_no_followup_rules(db: Session, today: date | None = None) -> list[dict]:
    """no_followup 型规则（R14）：【客户】超过 N 天无跟进记录 → 通知归属销售 + 分管主管。

    基准 = 最近一次跟进时间（无跟进则取客户创建时间）；
    幂等键含「第几个静默周」，同一静默周只提醒一次，之后每再满一周重提一次。
    """
    from sqlalchemy import func

    from app.models.customer import CrmCustomer
    from app.models.opportunity import CrmActivity

    today = today or date.today()
    rules = [
        r
        for r in db.query(CrmAutomationRule).filter(CrmAutomationRule.is_active.is_(True)).all()
        if (r.trigger or {}).get("type") == "no_followup"
    ]
    if not rules:
        return []
    last_act = dict(
        db.query(CrmActivity.customer_id, func.max(CrmActivity.occurred_at)).group_by(CrmActivity.customer_id).all()
    )
    runs: list[dict] = []
    for rule in rules:
        days = int((rule.trigger or {}).get("days") or 7)
        custs = db.query(CrmCustomer).filter(CrmCustomer.owner_id.isnot(None)).all()
        for c in custs:
            base = last_act.get(c.id) or c.created_at
            if base is None:
                continue
            stale_days = (today - base.date()).days
            if stale_days < days:
                continue
            event = DomainEvent(
                type="no_followup",
                table="crm_customers",
                record_id=c.id,
                record=c,
                semantic=f"w{stale_days // days}",  # 每满一周重提一次
            )
            try:
                runs.append(run_rule(db, rule, event))
            except Exception as e:
                runs.append({"rule": rule.name, "status": "failed", "result": {"error": str(e)[:200]}})
    db.commit()
    return runs


def daily_scan(db: Session, today: date | None = None) -> dict:
    """每日 08:30 入口：临期规则 + 跟进到期 + 延时动作到期。"""
    today = today or date.today()
    from app.services.lead_service import recycle_unfollowed_leads

    return {
        "date_approaching": run_date_approaching(db, today),
        "due_activities": scan_due_activities(db, today),
        "scheduled_actions": run_due_scheduled_actions(db, today),
        "recycled_leads": recycle_unfollowed_leads(db, today),  # R11：7 天未跟进回收
        "no_followup": run_no_followup_rules(db, today),  # R14：客户超时未跟进提醒
    }


def run_due_scheduled_actions(db: Session, today: date | None = None) -> list[dict]:
    """延时动作到期执行（05 §6 scheduled_action，P5 验收 3）。

    对每个到期项：重新加载源记录 → 评估 check 条件 → 成立执行 action / 不成立记 skipped。
    幂等：登记时唯一键 + 完成后 status 置 done/skipped 不再执行。
    """
    from app.automation import dsl
    from app.models.automation import CrmScheduledAction
    from datetime import datetime as _dt

    now = _dt.combine(today, _dt.max.time()) if today else _dt.now()
    due = (
        db.query(CrmScheduledAction)
        .filter(CrmScheduledAction.status == "pending", CrmScheduledAction.due_at <= now)
        .all()
    )
    runs: list[dict] = []
    for sa in due:
        # 重新加载源记录（可能已被删除 → 记 skipped）
        record = None
        if sa.source_table == "crm_activities":
            from app.models.opportunity import CrmActivity

            record = db.query(CrmActivity).filter(CrmActivity.id == sa.source_record_id).first()
        elif sa.source_table == "crm_deliveries":
            from app.models.order import CrmDelivery

            record = db.query(CrmDelivery).filter(CrmDelivery.id == sa.source_record_id).first()
        if record is None:
            sa.status = "skipped"
            sa.result = {"reason": "source record missing"}
            runs.append({"scheduled_action": sa.id, "status": "skipped"})
            continue

        # check 条件：支持「无更新跟进」等场景判定
        cond_ok = _evaluate_check(db, sa.check, record, sa)
        if not cond_ok:
            sa.status = "skipped"
            sa.result = {"reason": "check not satisfied"}
            runs.append({"scheduled_action": sa.id, "status": "skipped"})
            continue

        try:
            summary, _ = dsl.execute_actions(
                db, sa.action,
                {"record": record, "_rule_id": sa.rule_id, "_event_table": sa.source_table},
            )
            sa.status = "done"
            sa.result = summary
            runs.append({"scheduled_action": sa.id, "status": "done", "result": summary})
        except Exception as exc:  # noqa: BLE001 — 到期执行失败只记，可重放
            sa.status = "failed"
            sa.result = {"error": str(exc)[:200]}
            runs.append({"scheduled_action": sa.id, "status": "failed"})

    db.commit()
    return runs


def _evaluate_check(db: Session, check: dict | None, record, sa) -> bool:
    """评估到期检查条件。

    支持标准条件 DSL（eq/ne/in/...），外加专用判定 no_newer_activity：
    {"type": "no_newer_activity"} = 该客户在源跟进之后没有新的跟进记录（「N 天后未跟进」场景）。
    """
    if not check:
        return True
    if check.get("type") == "no_newer_activity":
        from datetime import datetime as _dt

        from app.models.opportunity import CrmActivity

        newer = (
            db.query(CrmActivity)
            .filter(
                CrmActivity.customer_id == getattr(record, "customer_id", None),
                CrmActivity.id != sa.source_record_id,
                CrmActivity.occurred_at > getattr(record, "occurred_at", _dt.min),
            )
            .first()
        )
        return newer is None
    from app.automation import dsl

    return dsl.match_condition(check, record)
