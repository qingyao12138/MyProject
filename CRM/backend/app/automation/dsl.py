"""规则 DSL：占位符解析、条件匹配、动作执行（05 §2）。

动作是列表按序执行，前一步产出（${new.<field>}）供后一步引用；
create_record 创建后递归派发 record_created 事件（深度≤3 防环），
这是 R1 自动交单 → R2 自动开荒 的串联机制。
"""

import re
from datetime import datetime, timedelta
from typing import Any, Callable

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError
from app.models.automation import CrmNotification
from app.models.opportunity import CrmActivity
from app.models.sys import SysUser
from app.models.template import CrmActionTemplate

_PLACEHOLDER = re.compile(r"\$\{(\w+)\.(\w+)\}")

# create_record 目标表 → ORM 模型（延迟 import 避免环）
_MODEL_MAP = {
    "crm_deliveries": ("app.models.order", "CrmDelivery"),
    "crm_orders": ("app.models.order", "CrmOrder"),
    "crm_activities": ("app.models.opportunity", "CrmActivity"),
    "crm_notifications": ("app.models.automation", "CrmNotification"),
    "crm_leads": ("app.models.lead", "CrmLead"),
    "crm_customers": ("app.models.customer", "CrmCustomer"),
    "crm_opportunities": ("app.models.opportunity", "CrmOpportunity"),
}

# 编号引擎目标表 → 单号列
_NUMBER_FIELD = {"crm_deliveries": "delivery_no", "crm_orders": "order_no"}


def _model_for(table: str):
    if table not in _MODEL_MAP:
        raise BadRequestError(f"动作目标表 {table} 不在白名单")
    mod_name, cls_name = _MODEL_MAP[table]
    import importlib

    return getattr(importlib.import_module(mod_name), cls_name)


def resolve(value: Any, context: dict) -> Any:
    """递归解析 ${record.<field>} / ${new.<field>} 占位符。"""
    if isinstance(value, str):
        # 整串即单个占位符时保留原始类型（int/datetime/bool），供 values 映射直填模型列
        # （R10：自动交单带入 提单人id/提单时间，str 化会让 DateTime/BigInteger 列拒收）
        full = _PLACEHOLDER.fullmatch(value)
        if full:
            obj = context.get(full.group(1))
            if obj is None:
                return None
            return getattr(obj, full.group(2), None) if hasattr(obj, full.group(2)) else None

        def repl(m: re.Match) -> str:
            obj = context.get(m.group(1))
            if obj is None:
                return ""
            v = getattr(obj, m.group(2), None) if hasattr(obj, m.group(2)) else None
            return "" if v is None else str(v)

        return _PLACEHOLDER.sub(repl, value)
    if isinstance(value, dict):
        return {k: resolve(v, context) for k, v in value.items()}
    if isinstance(value, list):
        return [resolve(v, context) for v in value]
    return value


def match_condition(condition: dict | None, record: Any) -> bool:
    """条件 DSL：all 组合，操作符 eq/ne/in/is_null/not_null（05 §2.2）。"""
    if not condition:
        return True
    for clause in condition.get("all", []):
        val = getattr(record, clause.get("field", ""), None)
        if "eq" in clause and val != clause["eq"]:
            return False
        if "ne" in clause and val == clause["ne"]:
            return False
        if "in" in clause and val not in clause["in"]:
            return False
        if clause.get("is_null") and val is not None:
            return False
        if clause.get("not_null") and val is None:
            return False
    return True


def _resolve_notify_targets(to: Any, record: Any, db: Session) -> list[int]:
    """通知对象：owner / collaborators / role:xxx / manager / self（05 §2.3 + R14）。"""
    if isinstance(to, str):
        to = [to]
    uids: list[int] = []
    for t in to or []:
        if t == "owner":
            uid = getattr(record, "owner_id", None)
            if uid:
                uids.append(uid)
        elif t == "manager":
            # R14：归属销售的分管主管（sys_users.manager_id）
            owner_uid = getattr(record, "owner_id", None)
            if owner_uid:
                mgr = db.query(SysUser).filter(SysUser.id == owner_uid).first()
                mid = getattr(mgr, "manager_id", None) if mgr else None
                if mid:
                    uids.append(mid)
        elif t == "self":
            # R14：记录本人（sys_users 事件：被调整权限的用户即记录自身）
            uid = getattr(record, "id", None)
            if uid:
                uids.append(uid)
        elif t == "collaborators":
            for uid in getattr(record, "collaborators", None) or []:
                uids.append(int(uid))
        elif t.startswith("role:"):
            role = t.split(":", 1)[1]
            uids.extend(u.id for u in db.query(SysUser).filter(SysUser.role == role, SysUser.is_active.is_(True)))
    return sorted(set(uids))


def _post_webhook(url: str | None, payload: dict, dry_run: bool = False) -> dict:
    """投递 JSON 到外部 webhook（企微机器人等）。dry_run 只记录不发送（可测）。

    网络失败不抛出——出站通知失败不应拖垮业务事务，错误记入结果供日志追溯。
    """
    if dry_run or not url:
        return {"ok": True, "dry_run": True, "url": url, "payload": payload}
    if not str(url).startswith("https://"):
        # 防 SSRF 明文通道：出站仅允许 https（P5 安全审计）
        return {"ok": False, "error": "webhook url must be https", "url": url}
    try:
        import json as _json
        import urllib.request

        req = urllib.request.Request(
            url,
            data=_json.dumps(payload, ensure_ascii=False).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=5) as resp:
            return {"ok": 200 <= resp.status < 300, "status": resp.status, "url": url}
    except Exception as exc:  # noqa: BLE001 — 出站失败仅记录
        return {"ok": False, "error": str(exc)[:200], "url": url}


def execute_actions(
    db: Session,
    actions: list[dict],
    context: dict,
    chain: Callable | None = None,
    depth: int = 0,
) -> tuple[dict, list]:
    """按序执行动作列表。返回 (结果摘要, 嵌套规则执行记录)。"""
    if isinstance(actions, dict):
        actions = [actions]
    created: dict[str, Any] = {}
    nested_runs: list = []

    for action in actions:
        atype = action.get("type")
        if atype == "create_record":
            target = action["target"]
            model = _model_for(target)
            values = resolve(action.get("values", {}), context)
            # 占位符解析后空串→None、数字串→int（外键列干净入库存）
            for k, v in list(values.items()):
                if k.endswith("_id"):
                    if v in ("", None):
                        values[k] = None
                    elif isinstance(v, str) and v.isdigit():
                        values[k] = int(v)
                if isinstance(v, str) and v == "" and k in ("contact_id", "remark", "deliver_date"):
                    values[k] = None
            if action.get("numbering"):
                from app.services.numbering import next_doc_no

                col = _NUMBER_FIELD.get(target)
                if not col:
                    raise BadRequestError(f"{target} 不支持编号引擎取号")
                values[col] = next_doc_no(db, action["numbering"])
            if target == "crm_deliveries":
                from app.services.delivery_service import auto_category

                values.setdefault("category", auto_category(db, values.get("customer_id")))
                # 黑盒 BUG-03：自动交单带出计划交付日（订单日+7），否则完成交付被日期校验卡死
                if not values.get("deliver_date"):
                    from datetime import date as _date, timedelta as _td

                    order_date = None
                    if values.get("order_id"):
                        from app.models.order import CrmOrder as _O

                        o = db.query(_O).filter(_O.id == values["order_id"]).first()
                        order_date = o.order_date if o else None
                    values["deliver_date"] = (order_date or _date.today()) + _td(days=7)
            rec = model(**values)
            db.add(rec)
            db.flush()
            created[target] = rec
            context["new"] = rec
            # 串联：新记录触发 record_created（R1→R2 由此衔接）
            if chain is not None and depth < 3:
                nested_runs.extend(
                    chain(
                        type="record_created",
                        table=target,
                        record_id=rec.id,
                        record=rec,
                        semantic="created",
                    )
                )

        elif atype == "create_activity":
            values = resolve(action, context)
            template = None
            if values.get("template_id"):
                template = (
                    db.query(CrmActionTemplate).filter(CrmActionTemplate.id == values["template_id"]).first()
                )
                if template:
                    template.use_count += 1
            activity = CrmActivity(
                subject=values.get("subject") or (template.name if template else "自动跟进"),
                method=values.get("method") or ((template.channels or ["phone"])[0] if template else "phone"),
                content=values.get("content") or (template.content_template if template else "自动创建的跟进任务"),
                occurred_at=datetime.now(),
                next_at=datetime.now() + timedelta(days=int(values.get("next_at_offset_days") or 0))
                if values.get("next_at_offset_days") is not None
                else None,
                customer_id=values.get("customer_id"),
                contact_id=values.get("contact_id"),
                opportunity_id=values.get("opportunity_id"),
                template_id=template.id if template else None,
                owner_id=values.get("owner_id") or getattr(context.get("record"), "owner_id", None) or 1,
            )
            db.add(activity)
            db.flush()
            created["crm_activities"] = activity

        elif atype == "notify":
            values = resolve(action, context)
            record = context.get("record")
            title = values.get("title") or "自动化通知"
            body = values.get("body")
            link = values.get("link")
            ntype = values.get("ntype") or "automation"
            uids = _resolve_notify_targets(action.get("to"), record, db)
            for uid in uids:
                db.add(
                    CrmNotification(
                        user_id=uid,
                        ntype=ntype,
                        title=title[:200],
                        body=(body or "")[:500] or None,
                        link=link,
                        is_read=False,
                        created_at=datetime.now(),
                    )
                )
            db.flush()
            created.setdefault("notifications", []).append({"to": uids, "title": title})

        elif atype == "schedule":
            # 延时动作（05 §6）：N 天后检查 check，成立则执行 then 动作
            from datetime import timedelta as _td

            from app.models.automation import CrmScheduledAction

            record = context.get("record")
            after_days = int(action.get("after_days") or 0)
            rule_id = int(context.get("_rule_id") or 0)
            source_table = action.get("source_table") or context.get("_event_table") or ""
            source_id = getattr(record, "id", 0)
            key = f"sched:{rule_id}:{source_table}:{source_id}"
            exists = (
                db.query(CrmScheduledAction)
                .filter(CrmScheduledAction.idempotency_key == key)
                .first()
            )
            if not exists:
                sa = CrmScheduledAction(
                    rule_id=rule_id,
                    source_table=source_table,
                    source_record_id=source_id,
                    idempotency_key=key,
                    due_at=datetime.now() + _td(days=after_days),
                    check=resolve(action.get("check"), context),
                    action=resolve(action.get("then") or [], context),
                    status="pending",
                )
                db.add(sa)
                db.flush()
                created["crm_scheduled_actions"] = sa

        elif atype == "webhook":
            # 出站动作（05 §6 预留）：投递 JSON 到外部 URL（企微机器人等）
            values = resolve(action, context)
            result = _post_webhook(
                url=values.get("url"),
                payload=values.get("payload")
                or {"msgtype": "text", "text": {"content": values.get("content", "")}},
                dry_run=bool(action.get("dry_run")) or bool(context.get("_webhook_dry_run")),
            )
            created.setdefault("webhooks", []).append(result)

        else:
            raise BadRequestError(f"未知动作类型 {atype}")

    summary = {
        "created": {
            t: ({"id": r.id, **{k: str(v) for k, v in vars(r).items() if not k.startswith("_") and k != "_sa_instance_state"}}
                if hasattr(r, "id") else r)
            for t, r in created.items()
            if t not in ("notifications", "webhooks", "crm_scheduled_actions")
        },
        "notifications": created.get("notifications", []),
        "webhooks": created.get("webhooks", []),
        "scheduled_actions": created.get("crm_scheduled_actions") is not None,
    }
    return summary, nested_runs
