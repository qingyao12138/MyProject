"""简版审计（02 §2 / 03 §5.5）：关键表的状态/owner/金额变更留痕，service 层统一写入。"""

from datetime import datetime

from sqlalchemy.orm import Session

from app.models.sys import SysAuditLog


def write_audit(
    db: Session,
    *,
    table_name: str,
    record_id: int,
    action: str,  # create/update/state_change/assign/delete
    operator_id: int,
    changed: dict | None = None,
) -> None:
    """写审计日志（随业务事务一起提交，不单独开事务）。"""
    db.add(
        SysAuditLog(
            table_name=table_name,
            record_id=record_id,
            action=action,
            changed=_jsonable(changed),
            operator_id=operator_id,
            created_at=datetime.now(),
        )
    )


def _jsonable(changed: dict | None) -> dict | None:
    """date/datetime/Decimal → JSON 安全的字符串。"""
    if not changed:
        return changed
    out = {}
    for field, diff in changed.items():
        out[field] = {
            "old": _scalar(diff.get("old")),
            "new": _scalar(diff.get("new")),
        }
    return out


def _scalar(v):
    if v is None or isinstance(v, (str, int, float, bool)):
        return v
    return str(v)  # date/datetime/Decimal


def diff_fields(old: dict, new: dict) -> dict:
    """{"field": {"old": x, "new": y}}，只留有变化的字段。"""
    changed = {}
    for k, v in new.items():
        if k in old and old[k] != v:
            changed[k] = {"old": old[k], "new": v}
    return changed
