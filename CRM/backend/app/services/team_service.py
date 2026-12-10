"""团队关系（R14）：主管邀请销售入队 / 销售申请离队，双方确认后写回 sys_users.manager_id。

为什么单独一张表而不是直接改 manager_id：
- 团队归属影响数据权限（team 范围 = 自己 + 分管销售），必须双方确认，不能单方生效；
- 申请留痕，主管/销售都能看到「谁邀请的、什么时候、处理结果」。

状态机：pending → accepted / declined / cancelled（撤回或失效）。

R16：能否带团队 / 能否入队改为权限点 `team.lead` / `team.join`（角色模板可配），
不再按 `role == "manager"/"sales"` 硬编码——自定义角色勾上即可参与团队关系。
"""

from datetime import datetime

from sqlalchemy import or_
from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, ForbiddenError, NotFoundError
from app.models.automation import CrmNotification
from app.models.sys import CrmTeamRequest, SysRole, SysUser, SysUserPermission
from app.utils.times import iso_local

KIND_INVITE = "invite"
KIND_LEAVE = "leave"
PENDING = "pending"
ACCEPTED = "accepted"
DECLINED = "declined"
CANCELLED = "cancelled"

# R16 团队权限点：lead=当主管带人（邀请/审批离队），join=可作为成员入队（接受邀请/申请离队）
PERM_LEAD = "team.lead"
PERM_JOIN = "team.join"


def _perms_of(db: Session, user: SysUser) -> dict[str, str]:
    from app.services.perms import load_user_perms

    return load_user_perms(db, user)


def can_lead(db: Session, user: SysUser) -> bool:
    from app.services.perms import can

    return can(_perms_of(db, user), PERM_LEAD)


def can_join(db: Session, user: SysUser) -> bool:
    from app.services.perms import can

    return can(_perms_of(db, user), PERM_JOIN)


def _joinable_role_codes(db: Session) -> list[str]:
    """具备「可入队」的角色编码（按各角色实际矩阵判定，含个人覆盖之前的角色值）。"""
    from app.services.perms import load_role_flat

    out: list[str] = []
    for r in db.query(SysRole).all():
        if load_role_flat(db, r.code).get(PERM_JOIN, "none") != "none":
            out.append(r.code)
    return out


def _role_names(db: Session) -> dict[str, str]:
    return {r.code: r.name for r in db.query(SysRole).all()}


def _brief(u: SysUser | None, names: dict[str, str] | None = None) -> dict | None:
    if not u:
        return None
    return {
        "id": u.id,
        "name": u.name,
        "username": u.username,
        "role": u.role,
        "role_name": (names or {}).get(u.role),
    }



def _notify(
    db: Session,
    user_id: int,
    ntype: str,
    title: str,
    body: str | None = None,
    ref_id: int | None = None,
) -> None:
    """站内通知（link 固定指到「我的团队」页；ref_id 供前端就地同意/拒绝）。"""
    db.add(
        CrmNotification(
            user_id=user_id,
            ntype=ntype,
            title=title,
            body=body,
            link="/team",
            ref_id=ref_id,
            is_read=False,
        )
    )


def _dump(db: Session, rows: list[CrmTeamRequest]) -> list[dict]:
    if not rows:
        return []
    ids = {r.manager_id for r in rows} | {r.sales_id for r in rows}
    users = {u.id: u for u in db.query(SysUser).filter(SysUser.id.in_(ids)).all()}
    names = _role_names(db)
    return [
        {
            "id": r.id,
            "kind": r.kind,
            "status": r.status,
            "message": r.message,
            "manager": _brief(users.get(r.manager_id), names),
            "sales": _brief(users.get(r.sales_id), names),
            "created_at": iso_local(r.created_at),
            "updated_at": iso_local(r.updated_at),
        }
        for r in rows
    ]


def overview(db: Session, user: SysUser) -> dict:
    """我的团队：当前主管、团队成员、待我处理、我已发出、历史记录。

    R16：主管视角 / 成员视角由 `team.lead` / `team.join` 决定，不再看 role 字符串。
    两者都开启时按主管视角展示（同时允许申请离队）。
    """
    perms = _perms_of(db, user)
    from app.services.perms import can

    lead = can(perms, PERM_LEAD)
    join = can(perms, PERM_JOIN)
    manager = (
        db.query(SysUser).filter(SysUser.id == user.manager_id).first() if user.manager_id else None
    )
    members = (
        db.query(SysUser)
        .filter(SysUser.manager_id == user.id, SysUser.is_active.is_(True))
        .order_by(SysUser.id)
        .all()
        if lead
        else []
    )

    incoming_q = db.query(CrmTeamRequest).filter(CrmTeamRequest.status == PENDING)
    outgoing_q = db.query(CrmTeamRequest).filter(CrmTeamRequest.status == PENDING)
    if lead:
        incoming = incoming_q.filter(
            CrmTeamRequest.kind == KIND_LEAVE, CrmTeamRequest.manager_id == user.id
        ).all()
        outgoing = outgoing_q.filter(
            CrmTeamRequest.kind == KIND_INVITE, CrmTeamRequest.manager_id == user.id
        ).all()
    else:
        incoming = incoming_q.filter(
            CrmTeamRequest.kind == KIND_INVITE, CrmTeamRequest.sales_id == user.id
        ).all()
        outgoing = outgoing_q.filter(
            CrmTeamRequest.kind == KIND_LEAVE, CrmTeamRequest.sales_id == user.id
        ).all()

    history = (
        db.query(CrmTeamRequest)
        .filter(
            CrmTeamRequest.status != PENDING,
            or_(
                CrmTeamRequest.manager_id == user.id,
                CrmTeamRequest.sales_id == user.id,
            ),
        )
        .order_by(CrmTeamRequest.updated_at.desc(), CrmTeamRequest.id.desc())
        .limit(20)
        .all()
    )

    leave_pending = bool(
        db.query(CrmTeamRequest)
        .filter(
            CrmTeamRequest.kind == KIND_LEAVE,
            CrmTeamRequest.sales_id == user.id,
            CrmTeamRequest.status == PENDING,
        )
        .first()
    )
    names = _role_names(db)
    return {
        "role": user.role,
        "can_lead": lead,
        "can_join": join,
        "manager": _brief(manager, names),
        "members": [_brief(m, names) for m in members],
        "incoming": _dump(db, incoming),
        "outgoing": _dump(db, outgoing),
        "history": _dump(db, history),
        # 能否申请离队：角色开放「可入队」+ 当前有主管 + 没有待处理的离队申请
        "can_request_leave": bool(join and manager and not leave_pending),
    }


def candidates(db: Session, manager: SysUser) -> list[dict]:
    """可邀请的成员：在职、角色具备「可入队」、未在本团队；带当前所属团队与待确认标记。"""
    pending = {
        r.sales_id: r.id
        for r in db.query(CrmTeamRequest)
        .filter(
            CrmTeamRequest.kind == KIND_INVITE,
            CrmTeamRequest.manager_id == manager.id,
            CrmTeamRequest.status == PENDING,
        )
        .all()
    }
    codes = _joinable_role_codes(db)
    if not codes:
        return []
    # 个人覆盖把 team.join 显式关掉的人不应出现在候选里
    blocked = {
        uid
        for (uid,) in db.query(SysUserPermission.user_id)
        .filter(SysUserPermission.perm_key == PERM_JOIN, SysUserPermission.scope == "none")
        .all()
    }
    q = db.query(SysUser).filter(
        SysUser.role.in_(codes),
        SysUser.is_active.is_(True),
        SysUser.id != manager.id,
        or_(SysUser.manager_id.is_(None), SysUser.manager_id != manager.id),
    )
    if blocked:
        q = q.filter(SysUser.id.notin_(blocked))
    rows = q.order_by(SysUser.name).all()
    mgr_ids = {u.manager_id for u in rows if u.manager_id}
    names = (
        {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(mgr_ids)).all()}
        if mgr_ids
        else {}
    )
    role_names = _role_names(db)
    return [
        {
            **_brief(u, role_names),
            "manager_name": names.get(u.manager_id),
            "pending_invite_id": pending.get(u.id),
        }
        for u in rows
    ]


def invite(db: Session, manager: SysUser, sales_id: int, message: str | None = None) -> CrmTeamRequest:
    if not can_lead(db, manager):
        raise ForbiddenError("当前角色未开放「带团队」权限，不能邀请成员")
    sales = db.query(SysUser).filter(SysUser.id == sales_id).first()
    if not sales or not sales.is_active:
        raise NotFoundError("销售不存在或已停用")
    if not can_join(db, sales):
        raise BadRequestError("该账号的角色未开放「可入队」，无法邀请")
    if sales.id == manager.id:
        raise BadRequestError("不能邀请自己")
    if sales.manager_id == manager.id:
        raise BadRequestError(f"{sales.name} 已在你的团队中")

    dup = (
        db.query(CrmTeamRequest)
        .filter(
            CrmTeamRequest.kind == KIND_INVITE,
            CrmTeamRequest.manager_id == manager.id,
            CrmTeamRequest.sales_id == sales.id,
            CrmTeamRequest.status == PENDING,
        )
        .first()
    )
    if dup:
        raise BadRequestError(f"已向 {sales.name} 发出邀请，等待对方处理")

    req = CrmTeamRequest(
        kind=KIND_INVITE,
        manager_id=manager.id,
        sales_id=sales.id,
        status=PENDING,
        message=message,
    )
    db.add(req)
    db.flush()
    _notify(
        db,
        sales.id,
        "team_invite",
        f"{manager.name} 邀请你加入团队",
        message or "同意后你将归属该主管，可查看团队内数据",
        req.id,
    )
    db.commit()
    db.refresh(req)
    return req


def request_leave(db: Session, sales: SysUser, message: str | None = None) -> CrmTeamRequest:
    if not can_join(db, sales):
        raise ForbiddenError("当前角色未开放「可入队」权限，不能申请离开团队")
    if not sales.manager_id:
        raise BadRequestError("当前不在任何团队中，无需申请")
    manager = db.query(SysUser).filter(SysUser.id == sales.manager_id).first()
    if not manager:
        raise BadRequestError("主管账号不存在，请联系管理员处理")
    dup = (
        db.query(CrmTeamRequest)
        .filter(
            CrmTeamRequest.kind == KIND_LEAVE,
            CrmTeamRequest.sales_id == sales.id,
            CrmTeamRequest.status == PENDING,
        )
        .first()
    )
    if dup:
        raise BadRequestError("已提交离队申请，等待主管处理")

    req = CrmTeamRequest(
        kind=KIND_LEAVE,
        manager_id=manager.id,
        sales_id=sales.id,
        status=PENDING,
        message=message,
    )
    db.add(req)
    db.flush()
    _notify(
        db,
        manager.id,
        "team_leave",
        f"{sales.name} 申请离开你的团队",
        message or "同意后该销售将不再归属你的团队，团队数据范围同步收窄",
        req.id,
    )
    db.commit()
    db.refresh(req)
    return req


def _resolve_audit(db: Session, operator: SysUser, sales: SysUser, old_manager: int | None, new_manager: int | None) -> None:
    from app.services.audit import write_audit

    write_audit(
        db,
        table_name="sys_users",
        record_id=sales.id,
        action="assign",
        operator_id=operator.id,
        changed={"manager_id": {"old": old_manager, "new": new_manager}},
    )


def respond(db: Session, user: SysUser, req_id: int, action: str) -> CrmTeamRequest:
    """处理申请：invite 由销售确认，leave 由主管确认。action=accept/decline。"""
    if action not in (ACCEPTED, DECLINED):
        raise BadRequestError("action 仅支持 accept / decline")
    req = db.query(CrmTeamRequest).filter(CrmTeamRequest.id == req_id).first()
    if not req:
        raise NotFoundError("申请不存在")
    if req.status != PENDING:
        raise BadRequestError("该申请已处理，请刷新后查看")

    if req.kind == KIND_INVITE:
        if req.sales_id != user.id:
            raise ForbiddenError("无权处理该邀请")
        if not can_join(db, user):
            raise ForbiddenError("当前角色未开放「可入队」权限，无法接受邀请")
        sales = user
        manager = db.query(SysUser).filter(SysUser.id == req.manager_id).first()
        if not manager or not manager.is_active:
            req.status = CANCELLED
            req.resolved_at = datetime.now()
            db.commit()
            raise BadRequestError("邀请已失效（主管账号不存在或已停用）")
        if action == ACCEPTED:
            old_manager = sales.manager_id
            sales.manager_id = manager.id
            req.status = ACCEPTED
            # 同一销售的其它待处理邀请自动作废，避免「接受 A 之后又被 B 拉走」
            for other in (
                db.query(CrmTeamRequest)
                .filter(
                    CrmTeamRequest.kind == KIND_INVITE,
                    CrmTeamRequest.sales_id == sales.id,
                    CrmTeamRequest.status == PENDING,
                    CrmTeamRequest.id != req.id,
                )
                .all()
            ):
                other.status = CANCELLED
                other.resolved_at = datetime.now()
                other.resolved_by = user.id
            _resolve_audit(db, user, sales, old_manager, manager.id)
            _notify(
                db,
                manager.id,
                "team_invite_result",
                f"{sales.name} 已同意加入你的团队",
                "团队成员与数据范围已即时更新",
                req.id,
            )
            if old_manager and old_manager != manager.id:
                old_mgr = db.query(SysUser).filter(SysUser.id == old_manager).first()
                if old_mgr:
                    _notify(
                        db,
                        old_mgr.id,
                        "team_change",
                        f"{sales.name} 已加入 {manager.name} 的团队",
                        None,
                        req.id,
                    )
        else:
            req.status = DECLINED
            _notify(
                db,
                manager.id,
                "team_invite_result",
                f"{sales.name} 拒绝了加入邀请",
                req.message,
                req.id,
            )
    else:  # leave
        if req.manager_id != user.id:
            raise ForbiddenError("无权处理该申请")
        sales = db.query(SysUser).filter(SysUser.id == req.sales_id).first()
        if not sales:
            req.status = CANCELLED
            req.resolved_at = datetime.now()
            db.commit()
            raise BadRequestError("该销售账号已不存在，申请已失效")
        if sales.manager_id != req.manager_id:
            req.status = CANCELLED
            req.resolved_at = datetime.now()
            db.commit()
            raise BadRequestError("该销售已不在你的团队，申请已自动失效")
        if action == ACCEPTED:
            sales.manager_id = None
            req.status = ACCEPTED
            _resolve_audit(db, user, sales, req.manager_id, None)
            _notify(
                db,
                sales.id,
                "team_leave_result",
                f"{user.name} 已同意你离开团队",
                "你现在没有归属主管，如需重新加入请联系主管邀请",
                req.id,
            )
        else:
            req.status = DECLINED
            _notify(
                db,
                sales.id,
                "team_leave_result",
                f"{user.name} 拒绝了你的离队申请",
                req.message,
                req.id,
            )

    req.resolved_at = datetime.now()
    req.resolved_by = user.id
    db.commit()
    db.refresh(req)
    return req


def cancel(db: Session, user: SysUser, req_id: int) -> CrmTeamRequest:
    """撤回自己发出的申请（未处理时）。"""
    req = db.query(CrmTeamRequest).filter(CrmTeamRequest.id == req_id).first()
    if not req:
        raise NotFoundError("申请不存在")
    if req.status != PENDING:
        raise BadRequestError("该申请已处理，无法撤回")
    if req.kind == KIND_INVITE:
        if req.manager_id != user.id:
            raise ForbiddenError("无权撤回该邀请")
        target_id, title = req.sales_id, f"{user.name} 撤回了加入团队邀请"
    else:
        if req.sales_id != user.id:
            raise ForbiddenError("无权撤回该申请")
        target_id, title = req.manager_id, f"{user.name} 撤回了离队申请"

    req.status = CANCELLED
    req.resolved_at = datetime.now()
    req.resolved_by = user.id
    _notify(db, target_id, "team_cancelled", title, None, req.id)
    db.commit()
    db.refresh(req)
    return req
