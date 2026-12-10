"""通用分页与错误响应模型（03 文档 §1）。"""

from datetime import datetime
from typing import Annotated, Generic, TypeVar

from pydantic import PlainSerializer

from pydantic import BaseModel

T = TypeVar("T")


class Page(BaseModel, Generic[T]):
    items: list[T]
    total: int
    page: int
    page_size: int


class OkResponse(BaseModel):
    ok: bool = True


def _ser_local(dt: datetime) -> str:
    """DTO 边界：naive 本地时间标注 +08:00（黑盒 BUG-17 / 06 ADR-7）。"""
    return dt.strftime("%Y-%m-%dT%H:%M:%S+08:00")


LocalDateTime = Annotated[datetime, PlainSerializer(_ser_local, return_type=str, when_used="json")]
