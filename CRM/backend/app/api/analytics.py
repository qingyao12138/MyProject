"""仪表盘统计 / 动作模板 / 审计日志端点（03 §3.2/§3.7，P4）。"""

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.sys import SysUser
from app.services import audit_query, stats_service, template_service

router = APIRouter(tags=["analytics"])


@router.get("/dashboard/stats")
def dashboard_stats(
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return stats_service.dashboard_stats(db, user)


@router.get("/action-templates")
def list_templates(
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return [
        {
            "id": t.id,
            "name": t.name,
            "atype": t.atype,
            "applicable_stage": t.applicable_stage,
            "content_template": t.content_template,
            "channels": t.channels,
            "trigger_cond": t.trigger_cond,
            "use_count": t.use_count,
            "is_active": t.is_active,
        }
        for t in template_service.list_templates(db)
    ]


@router.post("/action-templates")
def create_template(
    payload: dict,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    t = template_service.create_template(db, user, payload)
    return {"id": t.id, "name": t.name, "use_count": t.use_count}


@router.patch("/action-templates/{template_id}")
def update_template(
    template_id: int,
    payload: dict,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    t = template_service.update_template(db, user, template_id, payload)
    return {"id": t.id, "name": t.name, "is_active": t.is_active, "use_count": t.use_count}


@router.get("/audit-logs")
def list_audit_logs(
    table_name: str | None = None,
    record_id: int | None = None,
    action: str | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    items, total = audit_query.list_audit_logs(
        db, user, table_name=table_name, record_id=record_id, action=action, page=page, page_size=page_size
    )
    return {"items": items, "total": total, "page": page, "page_size": page_size}
