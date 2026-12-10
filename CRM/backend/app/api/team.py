"""团队关系端点（R14）：主管邀请销售 / 销售申请离队，对方确认后生效。

R16：邀请与离队按权限点鉴权（`team.lead` / `team.join`），自定义角色勾上即可用。
"""

from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, require_permission
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.team import InviteCreate, LeaveCreate, TeamRespond
from app.services import team_service

router = APIRouter(tags=["team"])

_lead = require_permission("team.lead", "带团队（邀请成员/处理离队）")
_join = require_permission("team.join", "入队（接受邀请/申请离队）")


@router.get("/team/overview")
def team_overview(user: SysUser = Depends(get_current_user), db: Session = Depends(get_db)):
    """我的团队：主管、成员、待处理、已发出、历史。"""
    return team_service.overview(db, user)


@router.get("/team/candidates")
def team_candidates(user: SysUser = Depends(_lead), db: Session = Depends(get_db)):
    """可邀请的成员（角色具备「可入队」、在职、未在本团队），带团队归属与待确认标记。"""
    return {"items": team_service.candidates(db, user)}


@router.post("/team/invites")
def create_invite(
    data: InviteCreate,
    user: SysUser = Depends(_lead),
    db: Session = Depends(get_db),
):
    req = team_service.invite(db, user, data.sales_id, data.message)
    return {"ok": True, "id": req.id, "status": req.status}


@router.post("/team/leave")
def create_leave(
    data: LeaveCreate,
    user: SysUser = Depends(_join),
    db: Session = Depends(get_db),
):
    req = team_service.request_leave(db, user, data.message)
    return {"ok": True, "id": req.id, "status": req.status}


@router.post("/team/requests/{req_id}/respond")
def respond_request(
    req_id: int,
    data: TeamRespond,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """同意/拒绝：邀请由销售确认，离队由主管确认（处理人身份在 service 内校验）。"""
    status = "accepted" if data.action == "accept" else "declined"
    req = team_service.respond(db, user, req_id, status)
    return {"ok": True, "id": req.id, "status": req.status}


@router.post("/team/requests/{req_id}/cancel")
def cancel_request(
    req_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    req = team_service.cancel(db, user, req_id)
    return {"ok": True, "id": req.id, "status": req.status}
