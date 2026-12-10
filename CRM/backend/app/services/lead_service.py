"""线索 service：CRUD、分配、标无效、转化向导（查重合并）。"""

from sqlalchemy import or_
from sqlalchemy.orm import Session

from app.core.errors import (
    DuplicateError,
    ForbiddenError,
    NotFoundError,
    StateConflictError,
)
from app.models.customer import CrmContact, CrmCustomer
from app.models.lead import CrmLead
from app.models.opportunity import CrmOpportunity
from app.models.sys import SysUser
from app.schemas.lead import (
    ConvertPreview,
    LeadAssign,
    LeadConvertRequest,
    LeadConvertResponse,
    LeadCreate,
    LeadInvalidate,
    LeadUpdate,
)
from app.services.scoping import (
    ROLE_ADMIN,
    ROLE_MANAGER,
    ensure_can_write,
    scoped_query,
)
from app.services.validators import ensure_dict_value


def _get_owned(db: Session, user: SysUser, lead_id: int) -> CrmLead:
    lead = scoped_query(db, user, CrmLead).filter(CrmLead.id == lead_id).first()
    if not lead:
        raise NotFoundError("线索不存在")
    return lead


def get_lead(db: Session, user: SysUser, lead_id: int) -> CrmLead:
    return _get_owned(db, user, lead_id)


def list_leads(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    status: str | None = None,
    source: str | None = None,
    keyword: str | None = None,
    owner_id: int | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[CrmLead], int]:
    q = scoped_query(db, user, CrmLead)
    from app.services.filters import apply_filters, FILTER_WHITELISTS

    q = apply_filters(q, CrmLead, filters, FILTER_WHITELISTS["leads"])
    if status:
        q = q.filter(CrmLead.status == status)
    if source:
        q = q.filter(CrmLead.source == source)
    if keyword:
        like = f"%{keyword}%"
        q = q.filter(or_(CrmLead.name.like(like), CrmLead.phone.like(like), CrmLead.wechat.like(like)))
    if owner_id:
        # R14：原用 is_all_data(角色) 限制，销售被授予线索全量后仍无法按归属人筛选；
        # q 已由 scoped_query 限定可见范围，这里只做收窄，不会越权。
        q = q.filter(CrmLead.owner_id == owner_id)
    total = q.count()
    items = q.order_by(CrmLead.updated_at.desc()).offset((page - 1) * page_size).limit(page_size).all()
    # 黑盒 LEAD-05：列表附带归属人姓名（sales 无权拉 /users，须由后端回填）
    _attach_owner_names(db, items)
    return items, total


def _attach_owner_names(db: Session, leads: list[CrmLead]) -> None:
    ids = {l.owner_id for l in leads}
    if not ids:
        return
    names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(ids)).all()}
    for l in leads:
        l.owner_name = names.get(l.owner_id)  # type: ignore[attr-defined]


def create_lead(db: Session, user: SysUser, data: LeadCreate) -> CrmLead:
    ensure_can_write(user, "leads", db=db)  # 黑盒 SEC-01：菜单未授予 ≠ 接口放行，服务端按角色鉴权
    ensure_dict_value(db, "lead_source", data.source)  # 黑盒 BUG-6
    dup = (
        db.query(CrmLead)
        .filter(
            CrmLead.name == data.name,
            CrmLead.phone == (data.phone or None),
            CrmLead.status.in_(["new", "working"]),
        )
        .first()
    )
    if dup:  # 黑盒 LEAD-02：同名同电话的活跃线索查重
        raise DuplicateError("同名同电话的线索已存在")
    lead = CrmLead(
        **data.model_dump(exclude_unset=True),
        status="new",
        owner_id=user.id,
        created_by=user.id,
    )
    db.add(lead)
    db.flush()
    from app.services.audit import write_audit

    write_audit(db, table_name="crm_leads", record_id=lead.id, action="create",
                operator_id=user.id, changed={"name": {"old": None, "new": lead.name}})
    db.commit()
    db.refresh(lead)
    # R14 埋点：线索新建
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="record_created", table="crm_leads", record_id=lead.id,
                              record=lead, semantic="created"))
    return lead


def update_lead(db: Session, user: SysUser, lead_id: int, data: LeadUpdate) -> CrmLead:
    ensure_can_write(user, "leads", "update", db=db)  # 黑盒 SEC-01：服务端写鉴权（与创建一致）
    lead = _get_owned(db, user, lead_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "leads", lead.owner_id, "update")
    if lead.status in ("converted", "invalid"):
        raise StateConflictError("已转化/已标无效的线索不可修改")
    payload = data.model_dump(exclude_unset=True)
    ensure_dict_value(db, "lead_source", payload.get("source"))  # 黑盒 BUG-6
    for k, v in payload.items():
        setattr(lead, k, v)
    db.commit()
    db.refresh(lead)
    return lead


def assign_lead(db: Session, user: SysUser, lead_id: int, data: LeadAssign) -> CrmLead:
    if user.role not in (ROLE_ADMIN, ROLE_MANAGER):
        raise ForbiddenError("仅主管/管理员可分配线索")  # 黑盒 BUG-11：权限不足用 403
    lead = db.query(CrmLead).filter(CrmLead.id == lead_id).first()
    if not lead:
        raise NotFoundError("线索不存在")
    target = db.query(SysUser).filter(SysUser.id == data.owner_id, SysUser.is_active.is_(True)).first()
    if not target:
        raise NotFoundError("目标用户不存在或已停用")
    lead.owner_id = data.owner_id
    db.commit()
    db.refresh(lead)
    return lead


def invalidate_lead(db: Session, user: SysUser, lead_id: int, data: LeadInvalidate) -> CrmLead:
    ensure_can_write(user, "leads", "invalidate", db=db)  # 黑盒 SEC-01：服务端写鉴权（与创建一致）
    lead = _get_owned(db, user, lead_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "leads", lead.owner_id, "invalidate")
    if lead.status in ("converted", "invalid"):
        raise StateConflictError("线索已是终态")
    old_status = lead.status
    lead.status = "invalid"
    lead.remark = (lead.remark or "") + f"\n[无效原因] {data.reason}"
    from app.services.audit import write_audit

    write_audit(db, table_name="crm_leads", record_id=lead.id, action="state_change",
                operator_id=user.id, changed={"status": {"old": old_status, "new": "invalid"}})
    db.commit()
    db.refresh(lead)
    # R14 埋点：线索标无效
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="field_changed", table="crm_leads", record_id=lead.id,
                              changed_field="status", old_value=old_status, new_value="invalid",
                              record=lead, semantic="invalid"))
    return lead


def recycle_unfollowed_leads(db: Session, today=None) -> int:
    """R11：转化占用保活——转化后 7 天内未产生任何跟进的客户，线索自动退回公共池。

    - 仅处理 status=converted 且转化时间距今 ≥7 天的线索；
    - 对应客户在「转化之后」没有任何 crm_activities 记录 → 判定未跟进；
    - 回收：status 回 new、清空转化回填、备注加【系统回收】标注（含原转化人），
      并给原转化人推站内通知。客户/联系人记录保留不删。
    """
    from datetime import date as _date, datetime as _dt

    from sqlalchemy import func as _func

    from app.models.automation import CrmNotification
    from app.models.customer import CrmCustomer
    from app.models.opportunity import CrmActivity
    from app.models.sys import SysUser

    today = today or _date.today()
    deadline = _dt.combine(today - __import__("datetime").timedelta(days=7), _dt.min.time())
    leads = (
        db.query(CrmLead)
        .filter(CrmLead.status == "converted", CrmLead.updated_at < deadline)
        .all()
    )
    recycled = 0
    for lead in leads:
        if not lead.converted_customer_id:
            continue
        followed = (
            db.query(_func.count(CrmActivity.id))
            .filter(CrmActivity.customer_id == lead.converted_customer_id)
            .scalar()
            or 0
        )
        if followed > 0:
            continue
        converter = db.query(SysUser).filter(SysUser.id == lead.owner_id).first()
        converter_name = converter.name if converter else f"#{lead.owner_id}"
        customer_name = (
            db.query(CrmCustomer.name).filter(CrmCustomer.id == lead.converted_customer_id).scalar()
            or f"#{lead.converted_customer_id}"
        )
        tag = f"【系统回收】超7天未跟进（{customer_name}），已自动退回线索池；原转化人：{converter_name}"
        lead.status = "new"
        lead.converted_customer_id = None
        lead.converted_contact_id = None
        lead.remark = f"{tag}。原备注：{lead.remark}" if lead.remark else tag
        if converter:
            db.add(CrmNotification(
                user_id=converter.id, ntype="automation", title=tag,
                link="/leads",
            ))
        recycled += 1
    if recycled:
        db.commit()
    return recycled


def convert_preview(db: Session, user: SysUser, lead_id: int) -> ConvertPreview:
    """查重建议：按名称/phone/wechat 匹配既有客户（黑盒 BUG-7：补名称维度）。"""
    lead = _get_owned(db, user, lead_id)
    matches: list[dict] = []
    seen: set[int] = set()

    def add(c, reason: str):
        if c.id not in seen:
            seen.add(c.id)
            matches.append({"customer_id": c.id, "name": c.name, "reason": reason, "grade": c.grade})

    if lead.name:
        for c in scoped_query(db, user, CrmCustomer).filter(CrmCustomer.name == lead.name).limit(5).all():
            add(c, "name")
    if lead.phone:
        for c in scoped_query(db, user, CrmCustomer).filter(CrmCustomer.phone == lead.phone).limit(5).all():
            add(c, "phone")
    if lead.wechat:
        for c in scoped_query(db, user, CrmCustomer).filter(CrmCustomer.wechat == lead.wechat).limit(5).all():
            add(c, "wechat")
    return ConvertPreview(matches=matches, suggestion="merge" if matches else "create_new")


def convert_lead(
    db: Session, user: SysUser, lead_id: int, data: LeadConvertRequest
) -> LeadConvertResponse:
    """转化向导：生成客户+联系人（或合并进既有客户），回填线索。"""
    ensure_can_write(user, "leads", "convert", db=db)  # 黑盒 SEC-01：服务端写鉴权（与创建一致）
    lead = _get_owned(db, user, lead_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "leads", lead.owner_id, "convert")
    if lead.status == "converted":
        raise StateConflictError("线索已转化")
    if lead.status == "invalid":
        raise StateConflictError("无效线索不可转化")

    # 合并进既有客户
    if data.merge_into_customer_id is not None:
        customer = (
            scoped_query(db, user, CrmCustomer)
            .filter(CrmCustomer.id == data.merge_into_customer_id)
            .first()
        )
        if not customer:
            raise NotFoundError("合并目标客户不存在")
    else:
        payload = data.customer.model_dump(exclude_unset=True)
        # 转化继承线索联系方式（未显式指定时），保证后续查重可命中
        payload.setdefault("phone", lead.phone)
        payload.setdefault("wechat", lead.wechat)
        payload.setdefault("source", lead.source)  # 黑盒 BUG-06：来源带入客户
        customer = CrmCustomer(
            **payload,
            status="active",
            owner_id=user.id,  # R11：线索池公共化——谁转化，客户归属谁（原 lead.owner 为录入人）
            created_by=user.id,
        )
        db.add(customer)
        db.flush()

    contact_id = None
    if data.contact is not None:
        contact = CrmContact(**data.contact.model_dump(exclude_unset=True), customer_id=customer.id)
        db.add(contact)
        db.flush()
        contact_id = contact.id

    opportunity_id = None
    if data.create_opportunity:
        opp = CrmOpportunity(
            name=data.opportunity_name or f"{customer.name}-新机会",
            customer_id=customer.id,
            contact_id=contact_id,
            stage="initial_visit",
            status="open",
            owner_id=lead.owner_id,
            created_by=user.id,
            # R15：与「新建机会」弹窗字段对齐
            amount=data.amount or 0,
            product_ids=data.product_ids,
            priority=data.priority,
            win_rate=data.win_rate,
            expected_date=data.expected_date,
            actual_amount=data.actual_amount,
            actual_date=data.actual_date,
            lost_reason=data.lost_reason,
        )
        db.add(opp)
        db.flush()
        opportunity_id = opp.id

    old_lead_status = lead.status
    lead.status = "converted"
    lead.owner_id = user.id  # R11 定稿：转化即归属——转化人成为线索归属（admin 可追溯被谁转化）
    lead.converted_customer_id = customer.id
    lead.converted_contact_id = contact_id
    db.commit()
    db.refresh(lead)
    # R14 埋点：线索转化（status→converted；新建的客户/商机已有各自的 record_created 埋点）
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="field_changed", table="crm_leads", record_id=lead.id,
                              changed_field="status", old_value=old_lead_status,
                              new_value="converted", record=lead, semantic="converted"))
    return LeadConvertResponse(
        customer_id=customer.id,
        contact_id=contact_id,
        opportunity_id=opportunity_id,
        lead=lead,
    )
