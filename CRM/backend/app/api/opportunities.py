"""机会与跟进端点（03 §3.5）。状态变更是显式动作端点（03 §5.1）。"""

from datetime import date, datetime

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.common import OkResponse, Page
from app.schemas.opportunity import (
    ActivityUpdate,
    ActivityCreate,
    ActivityOut,
    KanbanResponse,
    LoseRequest,
    OpportunityCreate,
    OpportunityOut,
    OpportunityUpdate,
)
from app.services import activity_service, opportunity_service

router = APIRouter(tags=["opportunities"])


@router.get("/opportunities", response_model=Page[OpportunityOut])
def list_opportunities(
    status: str | None = None,
    stage: str | None = None,
    customer_id: int | None = None,
    owner_id: int | None = None,
    expected_from: date | None = None,
    expected_to: date | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
    filters: str | None = Query(default=None, max_length=4000),
):
    items, total = opportunity_service.list_opportunities(
        db, user, filters=filters, status=status, stage=stage, customer_id=customer_id, owner_id=owner_id,
        expected_from=expected_from, expected_to=expected_to, page=page, page_size=page_size,
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.get("/opportunities/kanban", response_model=KanbanResponse)
def kanban(
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return opportunity_service.kanban(db, user)


@router.post("/opportunities", response_model=OpportunityOut)
def create_opportunity(
    data: OpportunityCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return opportunity_service.create_opportunity(db, user, data)


@router.get("/opportunities/{opp_id}", response_model=OpportunityOut)
def get_opportunity(
    opp_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return opportunity_service._get_owned(db, user, opp_id)


@router.patch("/opportunities/{opp_id}", response_model=OpportunityOut)
def update_opportunity(
    opp_id: int,
    data: OpportunityUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return opportunity_service.update_opportunity(db, user, opp_id, data)


@router.post("/opportunities/{opp_id}/win", response_model=OpportunityOut)
def win_opportunity(
    opp_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return opportunity_service.win_opportunity(db, user, opp_id)


@router.post("/opportunities/{opp_id}/lose", response_model=OpportunityOut)
def lose_opportunity(
    opp_id: int,
    data: LoseRequest,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return opportunity_service.lose_opportunity(db, user, opp_id, data)


@router.post("/opportunities/{opp_id}/to-order")
def to_order(
    opp_id: int,
    payload: dict | None = None,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """赢单转订单：mode=prefill（预填返回）/ mode=create（直接创建，需 product_id）。"""
    return opportunity_service.to_order(db, user, opp_id, payload or {})


@router.get("/activities", response_model=Page[ActivityOut])
def list_activities(
    customer_id: int | None = None,
    contact_id: int | None = None,  # R13：联系人表「跟进」联动——按沟通对象筛选
    opportunity_id: int | None = None,
    owner_id: int | None = None,
    method: str | None = None,
    start_date: datetime | None = None,
    end_date: datetime | None = None,
    next_at: bool = False,
    next_due: bool = False,
    # R11：跟进表分组视图——按「下次跟进」时间窗过滤（今日/本周）
    next_at_from: datetime | None = None,
    next_at_to: datetime | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
    filters: str | None = Query(default=None, max_length=4000),
):
    items, total = activity_service.list_activities(
        db, user, filters=filters, customer_id=customer_id, contact_id=contact_id,
        opportunity_id=opportunity_id,
        owner_id=owner_id, method=method, start_date=start_date, end_date=end_date,
        next_at=next_at, next_due=next_due, page=page, page_size=page_size,
        next_at_from=next_at_from, next_at_to=next_at_to,
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.post("/activities", response_model=ActivityOut)
def create_activity(
    data: ActivityCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return activity_service.create_activity(db, user, data)


@router.get("/activities/schedule")
def schedule(
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return activity_service.schedule(db, user)


@router.patch("/activities/{activity_id}", response_model=ActivityOut)
def update_activity(
    activity_id: int,
    data: ActivityUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """R13：跟进记录编辑（本人名下）。"""
    return activity_service.update_activity(db, user, activity_id, data)


@router.delete("/activities/{activity_id}", response_model=OkResponse)
def delete_activity(
    activity_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    activity_service.delete_activity(db, user, activity_id)
    return OkResponse()
