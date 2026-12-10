"""跟进记录 service：只增不改（写错删了重记），日程视图。

关联校验（黑盒 BUG-3/4）：customer/contact/opportunity 存在、归属一致、当前用户可见。
"""

from datetime import date, datetime, time, timedelta

from sqlalchemy import or_
from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, NotFoundError
from app.models.customer import CrmContact, CrmCustomer
from app.models.opportunity import CrmActivity, CrmOpportunity
from app.models.sys import SysUser
from app.schemas.opportunity import ActivityCreate
from app.services.scoping import ensure_can_write, scoped_query
from app.services.validators import ensure_dict_value


def attach_customer_names(db: Session, rows: list) -> None:
    """富化展示字段（黑盒 BUG-011）：跟进记录带出客户名；R11：沟通对象多选名。"""
    if not rows:
        return
    ids = {r.customer_id for r in rows if r.customer_id}
    uids = {r.owner_id for r in rows if r.owner_id}
    cids: set[int] = set()
    for r in rows:
        cids.update(r.contact_ids or [])
        if r.contact_id:
            cids.add(r.contact_id)
    names = {c.id: c.name for c in db.query(CrmCustomer).filter(CrmCustomer.id.in_(ids)).all()}
    user_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(uids)).all()}  # R13：跟单人
    contact_names = {c.id: c.name for c in db.query(CrmContact).filter(CrmContact.id.in_(cids)).all()}
    for r in rows:
        if r.customer_id:
            r.customer_name = names.get(r.customer_id)  # type: ignore[attr-defined]
        r.owner_name = user_names.get(r.owner_id)  # type: ignore[attr-defined]
        r.contact_names = [contact_names.get(cid) for cid in (r.contact_ids or ([r.contact_id] if r.contact_id else []))]  # type: ignore[attr-defined]


def attach_new_topics(db: Session, user: SysUser, rows: list, customer_id: int | None = None) -> None:
    """R16：本轮新增话题 = 本条 checklist − 该客户更早记录的话题并集。

    Base 语义：沟通内容列只显示"这一轮新聊了什么"，上一轮聊过的不再重复堆叠；
    累计进度仍看 progress（N/20）。可见性与列表同口径，避免把别人的记录算成"历史"。
    """
    if not rows:
        return
    cids = {r.customer_id for r in rows if r.customer_id}
    if not cids:  # 未关联客户的记录无从比较，原样展示
        for r in rows:
            r.new_topics = list(r.checklist or [])  # type: ignore[attr-defined]
        return
    q = follow_query(db, user, customer_id=customer_id) if customer_id is not None else follow_query(db, user)
    hist = (
        q.filter(CrmActivity.customer_id.in_(cids))
        .with_entities(CrmActivity.id, CrmActivity.customer_id, CrmActivity.occurred_at, CrmActivity.checklist)
        .all()
    )
    by_cust: dict[int, list] = {}
    for rid, cid, occ, cl in hist:
        by_cust.setdefault(cid, []).append((occ or datetime.min, rid, cl or []))
    new_map: dict[int, list] = {}
    for lst in by_cust.values():
        lst.sort(key=lambda x: (x[0], x[1]))  # 同日多条按 id 兜底先后
        seen: set[str] = set()
        for _occ, rid, cl in lst:
            new_map[rid] = [c for c in cl if c not in seen]
            seen.update(cl)
    for r in rows:
        r.new_topics = new_map.get(r.id, list(r.checklist or []))  # type: ignore[attr-defined]


def _validate_relations(db: Session, user: SysUser, data: ActivityCreate) -> None:
    if not any([data.customer_id, data.contact_id, data.opportunity_id, data.contact_ids]):
        raise BadRequestError("跟进必须关联客户/联系人/机会之一")
    if data.customer_id is not None:
        if not scoped_query(db, user, CrmCustomer).filter(CrmCustomer.id == data.customer_id).first():
            raise NotFoundError("客户不存在")
    # R11：沟通对象多选（Base 跟进.沟通对象）。校验存在 + 归属该客户（主归属或辅助归属）。
    contact_ids = list(dict.fromkeys([*(data.contact_ids or []), *([data.contact_id] if data.contact_id else [])]))
    for cid in contact_ids:
        contact = scoped_query(db, user, CrmContact).filter(CrmContact.id == cid).first()
        if not contact:
            raise NotFoundError("联系人不存在")
        if data.customer_id is not None:
            belongs = contact.customer_id == data.customer_id or data.customer_id in (contact.extra_customer_ids or [])
            if not belongs:
                raise BadRequestError("联系人不属于该客户")
    if data.opportunity_id is not None:
        opp = scoped_query(db, user, CrmOpportunity).filter(CrmOpportunity.id == data.opportunity_id).first()
        if not opp:
            raise NotFoundError("机会不存在")
        if data.customer_id is not None and opp.customer_id != data.customer_id:
            raise BadRequestError("机会不属于该客户")


def follow_query(db: Session, user: SysUser, *, customer_id: int | None = None, contact_id: int | None = None):
    """跟进记录的可见性（R14 定稿）。

    - 跟进表（跨客户视图）：按「跟进」模块的生效范围过滤，只能看到范围内的人记的跟进；
    - 客户/联系人下挂视图（客户列表「N 次」、客户 360、联系人「N 次」）：
      能看该客户/联系人，就能看它的全部跟进——与「能对该客户记跟进」同口径
      （create_activity 的关联校验用的就是客户读范围），避免出现「列表写 3 次、点开 0 条」。
    - 跟进模块整体关闭（read=none）时仍 403：模块关掉即不可看。
    """
    from app.core.errors import ForbiddenError
    from app.services.perms import load_user_perms, read_scope

    if read_scope(load_user_perms(db, user), "activities") == "none":
        return scoped_query(db, user, CrmActivity)  # 抛 403，模块整体关闭
    if customer_id is not None:
        try:
            if scoped_query(db, user, CrmCustomer).filter(CrmCustomer.id == customer_id).first():
                return db.query(CrmActivity).filter(CrmActivity.customer_id == customer_id)
        except ForbiddenError:
            pass
    if contact_id is not None:
        try:
            if scoped_query(db, user, CrmContact).filter(CrmContact.id == contact_id).first():
                return db.query(CrmActivity).filter(
                    or_(CrmActivity.contact_id == contact_id, CrmActivity.contact_ids.isnot(None))
                )
        except ForbiddenError:
            pass
    return scoped_query(db, user, CrmActivity)


def activities_of_customer(db: Session, user: SysUser, customer_id: int):
    """客户 360 的跟进时间线：与客户列表「N 次」同口径（能看客户即可看其跟进）。"""
    return follow_query(db, user, customer_id=customer_id)


def list_activities(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    customer_id: int | None = None,
    contact_id: int | None = None,  # R13：联系人表「跟进」联动——按沟通对象筛选
    opportunity_id: int | None = None,
    owner_id: int | None = None,
    method: str | None = None,
    start_date: datetime | None = None,
    end_date: datetime | None = None,
    next_at: bool = False,
    next_due: bool = False,
    next_at_from: datetime | None = None,  # R11：跟进表分组（下次跟进时间窗）
    next_at_to: datetime | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[CrmActivity], int]:
    q = follow_query(db, user, customer_id=customer_id, contact_id=contact_id)
    from app.services.filters import apply_filters, FILTER_WHITELISTS

    q = apply_filters(q, CrmActivity, filters, FILTER_WHITELISTS["activities"])
    if owner_id is not None:  # 黑盒 BUG-6
        q = q.filter(CrmActivity.owner_id == owner_id)
    if method:
        q = q.filter(CrmActivity.method == method)
    if start_date:
        q = q.filter(CrmActivity.occurred_at >= start_date)
    if end_date:
        q = q.filter(CrmActivity.occurred_at <= end_date)
    if next_at:
        q = q.filter(CrmActivity.next_at.isnot(None))
    if customer_id:
        q = q.filter(CrmActivity.customer_id == customer_id)
    if opportunity_id:
        q = q.filter(CrmActivity.opportunity_id == opportunity_id)
    if next_due:
        q = q.filter(CrmActivity.next_at.isnot(None), CrmActivity.next_at <= datetime.now())
    if next_at_from is not None:
        q = q.filter(CrmActivity.next_at >= next_at_from)
    if next_at_to is not None:
        q = q.filter(CrmActivity.next_at <= next_at_to)
    total = q.count()
    if contact_id is not None:
        # R13：沟通对象多选存 JSON，跨 MySQL/SQLite 统一 Python 侧过滤（先收窄再过滤）
        rows = (
            q.filter(or_(CrmActivity.contact_id == contact_id, CrmActivity.contact_ids.isnot(None)))
            .order_by(CrmActivity.occurred_at.desc(), CrmActivity.id.desc())  # R16：同日多条按 id 兜底，与增量口径一致
            .all()
        )
        rows = [a for a in rows if a.contact_id == contact_id or contact_id in (a.contact_ids or [])]
        total = len(rows)
        items = rows[(page - 1) * page_size : (page - 1) * page_size + page_size]
    else:
        items = (
            # R16：同日多条按 id 兜底，列表顺序与「本轮新增」计算口径一致
            q.order_by(CrmActivity.occurred_at.desc(), CrmActivity.id.desc())
            .offset((page - 1) * page_size)
            .limit(page_size)
            .all()
        )
    attach_customer_names(db, items)  # 黑盒 BUG-011
    attach_new_topics(db, user, items, customer_id=customer_id)  # R16：沟通内容只显示本轮新增
    return items, total


def compute_scores(checklist: list[str] | None, ratings: list[str | None]) -> tuple[int, str | None, bool]:
    """R10 Base 对齐（复核文档 §4.2 双评分模型）：
    - 跟单进度 = 沟通内容勾选数（Base「跟单进度/20」字段计数）；
    - 跟单质量 = 六维 A/B/C 计数规则：任一维未评→C；C 档≥3→C；A 档≥4→A；B 档≥4→B；其余→C。
      六维全空视为「未评」返回 None（与 Base 公式的差异：Base 无条件判 C，会污染未启用的历史记录）；
    - 转商机闸门（OR 任一）：勾到「设计方案」(i15) / 质量=A / 进度>12。
    """
    checklist = checklist or []
    progress = len(checklist)
    if not any(r is not None and r != "" for r in ratings):
        quality = None
    elif any(r is None or r == "" for r in ratings):
        quality = "C"
    else:
        c_cnt = sum(1 for r in ratings if r == "C")
        a_cnt = sum(1 for r in ratings if r == "A")
        b_cnt = sum(1 for r in ratings if r == "B")
        quality = "C" if c_cnt >= 3 else "A" if a_cnt >= 4 else "B" if b_cnt >= 4 else "C"
    gate_hit = ("i15" in checklist) or (quality == "A") or (progress > 12)
    return progress, quality, gate_hit


def create_activity(db: Session, user: SysUser, data: ActivityCreate) -> CrmActivity:
    ensure_can_write(user, "activities", db=db)
    _validate_relations(db, user, data)
    ensure_dict_value(db, "touch_method", data.method)  # 黑盒 BUG-6
    for item in data.checklist or []:  # R10：18 项推进清单逐项校验
        ensure_dict_value(db, "comm_checklist", item)

    payload = data.model_dump(exclude_unset=True)
    payload.setdefault("occurred_at", datetime.now())
    # R13：沟通内容=话题多选（Base 对齐）——content 留空时由勾选话题标签拼接（列 NOT NULL 兜底）
    if not data.content:
        from app.services.dict_service import get_dict_map

        dict_map = get_dict_map(db, "comm_checklist")
        payload["content"] = "、".join(dict_map.get(i, i) for i in data.checklist or []) or "未填写"
    # R11：沟通对象多选——contact_ids 全量落库，contact_id 取首个作主对象（兼容旧查询/展示）
    if data.contact_ids:
        ordered = list(dict.fromkeys([*data.contact_ids, *([data.contact_id] if data.contact_id else [])]))
        payload["contact_ids"] = ordered
        payload["contact_id"] = ordered[0]
    # R10：派生双评分 + 闸门（不接受前端传入，服务端算）
    progress, quality, gate_hit = compute_scores(
        data.checklist,
        [
            data.rating_urgency, data.rating_funding, data.rating_decision,
            data.rating_company, data.rating_product, data.rating_personal,
        ],
    )
    payload["progress"] = progress
    # R13：跟单质量手动填写——传入值优先；未传不派生
    payload["quality"] = data.quality
    payload["gate_hit"] = ("i15" in (data.checklist or [])) or (payload["quality"] == "A") or (progress > 12)
    activity = CrmActivity(**payload, owner_id=user.id)
    db.add(activity)
    if data.template_id:
        from app.services.template_service import bump_use_count

        bump_use_count(db, data.template_id)  # P4 验收 3：套用模板 use_count +1
    db.flush()
    # 创建流程发 record_created 事件（05 §3.1：R5 转商机闸门提醒在此消费）
    from app.automation.event_bus import DomainEvent, emit_or_rollback

    emit_or_rollback(
        db,
        DomainEvent(
            type="record_created",
            table="crm_activities",
            record_id=activity.id,
            record=activity,
            semantic="created",
        ),
    )
    db.commit()
    db.refresh(activity)
    attach_customer_names(db, [activity])  # R11：创建响应即带客户名/沟通对象名
    return activity


def update_activity(db: Session, user: SysUser, activity_id: int, data) -> CrmActivity:
    """R13：跟进记录编辑（本人名下；写错就地改，派生分重算）。"""
    ensure_can_write(user, "activities", "update", db=db)
    activity = scoped_query(db, user, CrmActivity).filter(CrmActivity.id == activity_id).first()
    if not activity:
        raise NotFoundError("跟进记录不存在")
    from app.services.perms import check_write_scope

    check_write_scope(db, user, "activities", activity.owner_id, "update")
    payload = data.model_dump(exclude_unset=True)
    if payload.get("method"):
        ensure_dict_value(db, "touch_method", payload["method"])
    for item in payload.get("checklist") or []:
        ensure_dict_value(db, "comm_checklist", item)
    if "contact_ids" in payload and payload["contact_ids"]:
        ordered = list(dict.fromkeys(payload["contact_ids"]))
        payload["contact_ids"] = ordered
        payload["contact_id"] = ordered[0]
    # 六维/checklist 变化后重算派生分
    ratings = [
        payload.get(f"rating_{k}", getattr(activity, f"rating_{k}"))
        for k in ("urgency", "funding", "decision", "company", "product", "personal")
    ]
    checklist = payload.get("checklist", activity.checklist)
    progress, _derived_quality, _ = compute_scores(checklist, ratings)
    payload["progress"] = progress
    if "quality" not in payload or payload.get("quality") is None:
        payload.pop("quality", None)  # 未手动填写则维持原值
    payload["gate_hit"] = ("i15" in (checklist or [])) or (getattr(activity, "quality", None) == "A" if "quality" not in payload else payload["quality"] == "A") or (progress > 12)
    # content 置空时回退话题拼接（与创建同规则）
    if "content" in payload and not payload["content"]:
        from app.services.dict_service import get_dict_map

        dict_map = get_dict_map(db, "comm_checklist")
        payload["content"] = "、".join(dict_map.get(i, i) for i in (checklist or [])) or "未填写"
    for k, v in payload.items():
        setattr(activity, k, v)
    db.commit()
    db.refresh(activity)
    attach_customer_names(db, [activity])
    return activity


def delete_activity(db: Session, user: SysUser, activity_id: int) -> None:
    """删除重记（无编辑，保证流水可信）。"""
    ensure_can_write(user, "activities", "delete", db=db)  # R14：删除开关关闭时 403
    activity = scoped_query(db, user, CrmActivity).filter(CrmActivity.id == activity_id).first()
    if not activity:
        raise NotFoundError("跟进记录不存在")
    from app.services.perms import check_write_scope

    check_write_scope(db, user, "activities", activity.owner_id, "delete")
    db.delete(activity)
    db.commit()


def schedule(db: Session, user: SysUser) -> dict:
    """跟进日程：今日到期 / 已逾期 / 本周内 三组。"""
    now = datetime.now()
    today_start = datetime.combine(date.today(), time.min)
    today_end = datetime.combine(date.today(), time.max)
    week_end = datetime.combine(date.today() + timedelta(days=7), time.max)

    def q_between(start: datetime | None, end: datetime) -> list[CrmActivity]:
        q = scoped_query(db, user, CrmActivity).filter(
            CrmActivity.next_at.isnot(None), CrmActivity.next_at <= end
        )
        if start is not None:
            q = q.filter(CrmActivity.next_at >= start)
        return q.order_by(CrmActivity.next_at.asc()).limit(50).all()

    from app.schemas.opportunity import ActivityOut

    groups = [q_between(None, now), q_between(today_start, today_end),
              q_between(today_end + timedelta(seconds=1), week_end)]
    for g in groups:  # 黑盒 BUG-011：日程带客户名
        attach_customer_names(db, g)
    return {
        "overdue": [ActivityOut.model_validate(a) for a in groups[0]],
        "today": [ActivityOut.model_validate(a) for a in groups[1]],
        "this_week": [ActivityOut.model_validate(a) for a in groups[2]],
    }
