"""审计日志查询（P4 验收第 4 条：关键变更可查操作人与前后值）。"""

from sqlalchemy import desc
from sqlalchemy.orm import Session

from app.models.sys import SysAuditLog, SysUser
from app.services.scoping import ROLE_ADMIN, ROLE_MANAGER
from app.utils.times import iso_local


def list_audit_logs(
    db: Session,
    user: SysUser,
    *,
    table_name: str | None = None,
    record_id: int | None = None,
    operator_id: int | None = None,
    action: str | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[dict], int]:
    """admin/manager 可查（黑盒 BUG-016：交付/运营无审计菜单，读接口同步收紧为 403）。"""
    if user.role not in (ROLE_ADMIN, ROLE_MANAGER):
        from app.core.errors import ForbiddenError

        raise ForbiddenError("无权查看审计日志")
    q = db.query(SysAuditLog)
    if table_name:
        q = q.filter(SysAuditLog.table_name == table_name)
    if record_id is not None:
        q = q.filter(SysAuditLog.record_id == record_id)
    if operator_id is not None:
        q = q.filter(SysAuditLog.operator_id == operator_id)
    if action:
        q = q.filter(SysAuditLog.action == action)
    total = q.count()
    rows = q.order_by(desc(SysAuditLog.id)).offset((page - 1) * page_size).limit(page_size).all()
    names = {
        u.id: u.name
        for u in db.query(SysUser).filter(SysUser.id.in_({r.operator_id for r in rows} or {0}))
    }
    items = [
        {
            "id": r.id,
            "table_name": r.table_name,
            "record_id": r.record_id,
            "action": r.action,
            "changed": r.changed,
            "operator_id": r.operator_id,
            "operator_name": names.get(r.operator_id, str(r.operator_id)),
            "created_at": iso_local(r.created_at),
        }
        for r in rows
    ]
    return items, total
