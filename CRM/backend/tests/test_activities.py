"""跟进记录用例：只增不改、日程分组。"""

from datetime import datetime, timedelta

from tests.conftest import auth_header, make_user


def test_activity_requires_relation(client):
    _, token = make_user(client)
    resp = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "裸记录"},
        headers=auth_header(token),
    )
    assert resp.status_code == 400


def test_activity_create_and_delete_recreate(client):
    _, token = make_user(client)
    cid = client.post(
        "/api/v1/customers", json={"name": "同鑫"}, headers=auth_header(token)
    ).json()["item"]["id"]
    activity = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "沟通方案", "customer_id": cid},
        headers=auth_header(token),
    ).json()
    # 无编辑端点，只可删除重记
    resp = client.delete(f"/api/v1/activities/{activity['id']}", headers=auth_header(token))
    assert resp.status_code == 200
    assert client.get("/api/v1/activities", headers=auth_header(token)).json()["total"] == 0


def test_schedule_groups(client):
    _, token = make_user(client)
    cid = client.post(
        "/api/v1/customers", json={"name": "同鑫"}, headers=auth_header(token)
    ).json()["item"]["id"]
    # 逾期
    client.post(
        "/api/v1/activities",
        json={
            "method": "wechat", "content": "昨天该跟",
            "customer_id": cid,
            "next_at": (datetime.now() - timedelta(days=1)).isoformat(),
        },
        headers=auth_header(token),
    )
    # 今日到期（+1 分钟而非 +2 小时：避免 22 点后跑测试跨午夜落进 this_week 的 flaky）
    client.post(
        "/api/v1/activities",
        json={
            "method": "phone", "content": "今天跟",
            "customer_id": cid,
            "next_at": (datetime.now() + timedelta(minutes=1)).isoformat(),
        },
        headers=auth_header(token),
    )
    resp = client.get("/api/v1/activities/schedule", headers=auth_header(token))
    assert resp.status_code == 200
    body = resp.json()
    assert len(body["overdue"]) == 1
    assert len(body["today"]) == 1


def test_new_topics_incremental_only(client):
    """R16：沟通内容列只返回「本轮新增」话题（前几轮聊过的不再重复），累计进度仍为全量。"""
    _, token = make_user(client)
    h = auth_header(token)
    cid = client.post(
        "/api/v1/customers", json={"name": "增量话题客户"}, headers=h
    ).json()["item"]["id"]
    rounds = [
        ("2026-10-01 12:00:00", ["i1", "i2"]),
        ("2026-10-05 12:00:00", ["i1", "i2", "i3"]),  # 前端按累计口径提交历史并集
        ("2026-10-10 12:00:00", ["i1", "i2", "i3", "i4", "i5"]),
    ]
    for occurred_at, checklist in rounds:
        resp = client.post(
            "/api/v1/activities",
            json={"method": "phone", "customer_id": cid, "checklist": checklist, "occurred_at": occurred_at},
            headers=h,
        )
        assert resp.status_code == 200, resp.text

    items = client.get(f"/api/v1/activities?customer_id={cid}&page_size=50", headers=h).json()["items"]
    # 倒序返回：最新一条在前
    assert [i["new_topics"] for i in items] == [["i4", "i5"], ["i3"], ["i1", "i2"]]
    # 进度仍是累计口径
    assert [i["progress"] for i in items] == [5, 3, 2]

    # 客户 360 时间线同口径
    acts = client.get(f"/api/v1/customers/{cid}/360", headers=h).json()["activities"]
    assert acts[0]["new_topics"] == ["i4", "i5"]
    assert acts[-1]["new_topics"] == ["i1", "i2"]
