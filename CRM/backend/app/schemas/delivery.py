"""交付模型。"""

from datetime import date

from app.schemas.common import LocalDateTime
from pydantic import BaseModel, Field


class DeliveryUpdate(BaseModel):
    """paid 后订单只改物流/备注；交付单这里只改日期/协同人/备注 + 状态流转（category 不可改）。
    R10 Base 对齐：stage（10 段交付阶段，字典 delivery_stage）人工逐段推进。
    """

    status: str | None = Field(default=None, pattern="^(pending|delivering|delivered|cancelled)$")
    stage: str | None = Field(
        default=None,
        pattern="^(waiting|starting|collecting|executing|first_result|re_result|agreed|confirmed|long_term|after_sales)$",
    )
    deliver_date: date | None = None
    collaborators: list[int] | None = None
    remark: str | None = None


class DeliveryOut(BaseModel):
    id: int
    delivery_no: str
    order_id: int
    order_no: str | None = None  # 黑盒 BUG-009：来源订单号
    customer_id: int
    customer_name: str | None = None  # 黑盒 BUG-009：关联客户
    contact_id: int | None
    product_id: int
    product_name: str | None = None  # 黑盒 BUG-009：交付产品
    quantity: int
    deliver_date: date | None
    status: str
    stage: str = "waiting"  # 10 段交付阶段（Base 对齐，默认等待分配）
    stage_label: str | None = None  # 阶段中文（富化）
    submitter_id: int | None = None  # 提单人（=订单创建人，Base 对齐）
    submitter_name: str | None = None  # R11：提单人姓名（富化）
    submit_at: LocalDateTime | None = None  # 提单日期（=订单创建时间）
    accepted_at: LocalDateTime | None = None  # 接单日期（开始交付时补填）
    category: str
    is_auto: bool
    owner_id: int
    owner_name: str | None = None  # R11：交付人/接单人姓名（富化）
    collaborators: list | None
    remark: str | None
    created_at: LocalDateTime
    updated_at: LocalDateTime

    model_config = {"from_attributes": True}
