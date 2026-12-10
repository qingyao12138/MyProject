"""P5 验收 3：延时动作（3 天后未跟进→通知主管）+ webhook 出站（dry-run）。"""

from datetime import datetime, timedelta

from app.automation.scheduler import daily_scan, run_due_scheduled_actions
from app.models.automation import CrmAutomationRule, CrmNotification, CrmScheduledAction
from tests.conftest import auth_header, make_user
from tests.test_numbering import setup_customer


def make_rule(db):
    rule = CrmAutomationRule(
        name="3天后未跟进升级主管",
        trigger={"type": "record_created", "table": "crm_activities"},
        condition=None,
        action=[{
            "type": "schedule",
            "source_table": "crm_activities",
            "after_days": 3,
            "check": {"type": "no_newer_activity"},
            "then": [{
                "type": "notify",
                "to": "role:manager",
                "ntype": "automation",
                "title": "跟进超过 3 天未继续，请主管关注",
                "link": "/activities/schedule",
            }],
        }],
        is_builtin=False,
        is_active=True,
    )
    db.add(rule)
    db.commit()
    return rule


def test_scheduled_action_created_and_fires(client, db):
    """验收 3：创建跟进 → 3 天后到期扫描 → 通知主管；同日幂等。"""
    make_rule(db)
    manager = make_user(client, username="m1", role="manager")
    _, token = make_user(client)
    cid = setup_customer(client, token)

    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "首次沟通", "customer_id": cid},
        headers=auth_header(token),
    )
    # 触发 record_created → 登记延时动作
    sa = db.query(CrmScheduledAction).first()
    assert sa is not None and sa.status == "pending"
    assert sa.due_at > datetime.now()  # 3 天后

    # 未到期 → 不执行
    run_due_scheduled_actions(db, today=datetime.now().date())
    assert db.query(CrmScheduledAction).first().status == "pending"

    # 快进到 3 天后
    sa.due_at = datetime.now() - timedelta(hours=1)
    db.commit()
    run_due_scheduled_actions(db, today=datetime.now().date())
    sa = db.query(CrmScheduledAction).first()
    assert sa.status == "done"

    # 主管收到通知
    notes = db.query(CrmNotification).filter_by(ntype="automation").all()
    assert any("3 天" in n.title or "主管" in n.title for n in notes)
    assert any(n.user_id == manager[0]["id"] for n in notes)

    # 同日重扫：幂等，不再执行
    before = db.query(CrmNotification).count()
    run_due_scheduled_actions(db, today=datetime.now().date())
    assert db.query(CrmNotification).count() == before


def test_scheduled_action_skipped_when_followed_up(client, db):
    """「未跟进」判定：3 天内有新跟进 → 跳过不通知。"""
    make_rule(db)
    make_user(client, username="m1", role="manager")
    _, token = make_user(client)
    cid = setup_customer(client, token)

    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "第一次", "customer_id": cid},
        headers=auth_header(token),
    )
    # 第二天又有新跟进（= 已跟进）
    client.post(
        "/api/v1/activities",
        json={"method": "wechat", "content": "第二次", "customer_id": cid},
        headers=auth_header(token),
    )
    sa = db.query(CrmScheduledAction).first()
    sa.due_at = datetime.now() - timedelta(hours=1)
    db.commit()
    run_due_scheduled_actions(db, today=datetime.now().date())
    assert db.query(CrmScheduledAction).first().status == "skipped"
    notes = db.query(CrmNotification).filter_by(ntype="automation").all()
    assert not any("主管" in n.title for n in notes)


def test_scheduled_action_idempotent_registration(client, db):
    """同一源记录重复触发只登记一次（唯一幂等键）。"""
    make_rule(db)
    _, token = make_user(client)
    cid = setup_customer(client, token)
    act = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "x", "customer_id": cid},
        headers=auth_header(token),
    ).json()
    # 手工重放 record_created 事件
    from app.automation.event_bus import DomainEvent, emit

    from app.models.opportunity import CrmActivity

    record = db.query(CrmActivity).get(act["id"])
    emit(db, DomainEvent(type="record_created", table="crm_activities", record_id=record.id, record=record))
    db.commit()
    assert db.query(CrmScheduledAction).count() == 1


def test_webhook_dry_run(client, db):
    """webhook 动作 dry-run：记录 payload 不外发（可测）。"""
    from app.automation import dsl

    db.add(CrmAutomationRule(
        name="webhook-rule",
        trigger={"type": "field_changed", "table": "crm_orders", "field": "status", "to": "paid"},
        action=[{
            "type": "webhook",
            "url": "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=test",
            "payload": {"msgtype": "text", "text": {"content": "订单已支付"}},
            "dry_run": True,
        }],
        is_builtin=False, is_active=True,
    ))
    db.commit()

    summary, _ = dsl.execute_actions(
        db,
        [{"type": "webhook", "url": "https://example.invalid/hook",
          "payload": {"msgtype": "text", "text": {"content": "hi"}}, "dry_run": True}],
        {"record": None},
    )
    assert summary["webhooks"] and summary["webhooks"][0]["dry_run"] is True


def test_daily_scan_includes_scheduled(client, db):
    """daily_scan 同场执行延时动作扫描。"""
    make_rule(db)
    _, token = make_user(client)
    cid = setup_customer(client, token)
    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "x", "customer_id": cid},
        headers=auth_header(token),
    )
    sa = db.query(CrmScheduledAction).first()
    sa.due_at = datetime.now() - timedelta(hours=1)
    db.commit()
    result = daily_scan(db, today=datetime.now().date())
    assert "scheduled_actions" in result
    assert result["scheduled_actions"] and result["scheduled_actions"][0]["status"] == "done"
