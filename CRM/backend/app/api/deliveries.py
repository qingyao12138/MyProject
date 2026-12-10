"""交付端点（03 §3.6）+ 自动化管理 + 通知（§3.7）。"""

from datetime import date

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, require_permission
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.common import Page
from app.schemas.delivery import DeliveryOut, DeliveryUpdate
from app.services import automation_service, delivery_service
from app.utils.times import iso_local

router = APIRouter(tags=["deliveries-automation"])

_manage_automation = require_permission("automation.manage", "管理自动化规则")


# ---- 交付 ----

@router.get("/deliveries", response_model=Page[DeliveryOut])
def list_deliveries(
    status: str | None = None,
    category: str | None = None,  # pioneer/repurchase（04 §2.8 两个分组）
    keyword: str | None = None,
    order_id: int | None = None,
    customer_id: int | None = None,
    date_from: date | None = None,
    date_to: date | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    items, total = delivery_service.list_deliveries(
        db, user, status=status, category=category, keyword=keyword,
        order_id=order_id, customer_id=customer_id,
        date_from=date_from, date_to=date_to, page=page, page_size=page_size,
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.get("/deliveries/{delivery_id}", response_model=DeliveryOut)
def get_delivery(
    delivery_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return delivery_service._get_owned(db, user, delivery_id)


@router.patch("/deliveries/{delivery_id}", response_model=DeliveryOut)
def update_delivery(
    delivery_id: int,
    data: DeliveryUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return delivery_service.update_delivery(db, user, delivery_id, data)


# ---- 自动化规则 ----

@router.get("/automation/rules")
def list_rules(operator: SysUser = Depends(_manage_automation), db: Session = Depends(get_db)):
    # R15：按 automation.manage 权限点判断（自定义角色被授予后同样可访问）
    return automation_service.list_rules(db)


@router.patch("/automation/rules/{rule_id}/toggle")
def toggle_rule(
    rule_id: int,
    is_active: bool,
    operator: SysUser = Depends(_manage_automation),
    db: Session = Depends(get_db),
):
    return automation_service.toggle_rule(operator, db, rule_id, is_active)


@router.get("/automation/runs")
def list_runs(
    rule_id: int | None = None,
    status: str | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    # 执行日志含规则细节：需要自动化管理权或审计读权限（R15 改按权限点）
    from app.services.perms import can, load_user_perms

    if not (can(load_user_perms(db, user), "automation.manage") or can(load_user_perms(db, user), "audit.read")):
        from app.core.errors import NotFoundError

        raise NotFoundError("无权查看执行日志")
    items, total = automation_service.list_runs(
        db, rule_id=rule_id, status=status, page=page, page_size=page_size
    )
    return {"items": items, "total": total, "page": page, "page_size": page_size}


# ---- 通知 ----

@router.get("/notifications")
def list_notifications(
    unread_only: bool = False,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    rows, total, unread = automation_service.list_notifications(
        db, user, unread_only=unread_only, page=page, page_size=page_size
    )
    return {
        "items": [
            {
                "id": n.id,
                "ntype": n.ntype,
                "title": n.title,
                "body": n.body,
                "link": n.link,
                "ref_id": n.ref_id,
                "is_read": n.is_read,
                "created_at": iso_local(n.created_at),
            }
            for n in rows
        ],
        "total": total,
        "unread": unread,
        "page": page,
        "page_size": page_size,
    }


@router.post("/notifications/read")
def mark_read(
    payload: dict | None = None,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """已读标记：body {"ids":[...]} 精确标记；缺省/空 = 全部已读（黑盒 BUG-9）。"""
    ids = (payload or {}).get("ids")
    return {"marked": automation_service.mark_read(db, user, ids)}
