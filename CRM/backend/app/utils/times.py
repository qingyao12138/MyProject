"""时间序列化（黑盒 BUG-17）：存储 naive 本地时间（06 ADR-7），DTO 边界统一 +08:00。"""

from datetime import date, datetime, time
from decimal import Decimal
from typing import Any


def iso_local(dt: datetime | date | None) -> str | None:
    """datetime → 2026-09-29T10:00:00+08:00；date → 2026-09-29。"""
    if dt is None:
        return None
    if isinstance(dt, datetime):
        return dt.strftime("%Y-%m-%dT%H:%M:%S+08:00")
    return dt.isoformat()


def dump_row(obj: Any) -> dict:
    """ORM 行 → dict：datetime 标 +08:00、Decimal → float（供无 response_model 的返回）。
    R10：同时带出 service 富化的展示属性（customer_name/receivable/stage_label 等）。
    """
    out: dict = {}
    col_names = set(obj.__table__.columns.keys())
    keys = list(obj.__table__.columns.keys())
    keys += [k for k in vars(obj).keys() if k not in col_names and k != "_sa_instance_state"]
    for col in keys:
        v = getattr(obj, col, None)
        if isinstance(v, datetime):
            v = iso_local(v)
        elif isinstance(v, (date, time)):
            v = v.isoformat()
        elif isinstance(v, Decimal):
            v = float(v)
        out[col] = v
    return out
