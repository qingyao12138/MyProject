"""团队关系请求模型（R14）。"""

from typing import Literal

from pydantic import BaseModel, Field


class InviteCreate(BaseModel):
    sales_id: int
    message: str | None = Field(default=None, max_length=200)


class LeaveCreate(BaseModel):
    message: str | None = Field(default=None, max_length=200)


class TeamRespond(BaseModel):
    action: Literal["accept", "decline"]
