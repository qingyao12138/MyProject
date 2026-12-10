"""机会与跟进模型。"""

from datetime import date, datetime

from app.schemas.common import LocalDateTime
from pydantic import BaseModel, Field, field_validator


class _AmountCheck(BaseModel):
    @field_validator("amount", check_fields=False)
    @classmethod
    def _two_decimals(cls, v: float | None) -> float | None:
        if v is not None and round(v, 2) != v:
            raise ValueError("金额最多两位小数")
        return v


class OpportunityCreate(_AmountCheck):
    name: str | None = Field(default=None, max_length=200)  # R13：商机名称退役——留空由客户名自动生成
    customer_id: int
    contact_id: int | None = None
    stage: str = "initial_visit"
    amount: float = Field(default=0, ge=0, le=1e10)
    win_rate: int | None = Field(default=None, ge=0, le=100)
    expected_date: date | None = None
    next_action: str | None = Field(default=None, max_length=300)
    competitors: str | None = Field(default=None, max_length=200)
    product_ids: list[int] | None = None  # R11：意向产品多选（Base 商机类型）
    priority: str | None = Field(default=None, pattern="^(high|medium|low)$")  # R13 优先程度
    actual_amount: float | None = Field(default=None, ge=0, le=1e10)  # R13 实际成交金额（选填）
    actual_date: date | None = None  # R13 实际成交日期（选填）
    lost_reason: str | None = Field(default=None, max_length=300)  # R13 丢单分析（选填）
    remark: str | None = None


class OpportunityUpdate(_AmountCheck):
    """仅 open 状态可改 stage/金额（service 校验）。"""

    name: str | None = Field(default=None, min_length=1, max_length=200)
    contact_id: int | None = None
    stage: str | None = None
    amount: float | None = Field(default=None, ge=0, le=1e10)
    win_rate: int | None = Field(default=None, ge=0, le=100)
    expected_date: date | None = None
    next_action: str | None = Field(default=None, max_length=300)
    competitors: str | None = Field(default=None, max_length=200)
    product_ids: list[int] | None = None
    priority: str | None = Field(default=None, pattern="^(high|medium|low)$")
    remark: str | None = None


class OpportunityOut(BaseModel):
    id: int
    name: str
    customer_id: int
    contact_id: int | None
    stage: str
    status: str
    amount: float
    win_rate: int | None
    expected_date: date | None
    next_action: str | None
    lost_reason: str | None
    competitors: str | None
    product_ids: list | None = None  # R11：意向产品多选
    product_names: list | None = None  # R11：富化 [name,...]
    customer_name: str | None = None  # R13 关联客户
    owner_name: str | None = None  # R13 商机人（创建人）
    priority: str | None = None  # R13 优先程度
    actual_amount: float | None = None  # R13 实际成交金额
    actual_date: date | None = None  # R13 实际成交日期
    order_id: int | None = None  # R13 关联订单富化
    order_no: str | None = None  # R13 关联订单编号
    remark: str | None
    won_at: LocalDateTime | None
    owner_id: int
    created_by: int
    created_at: LocalDateTime
    updated_at: LocalDateTime

    model_config = {"from_attributes": True}


class LoseRequest(BaseModel):
    lost_reason: str = Field(min_length=1, max_length=300)


class KanbanCard(BaseModel):
    id: int
    name: str
    customer: str | None = None
    amount: float
    win_rate: int | None
    next_action: str | None
    overdue: bool = False
    expected_date: date | None


class KanbanColumn(BaseModel):
    stage: str
    label: str
    count: int
    amount: float
    cards: list[KanbanCard]


class KanbanResponse(BaseModel):
    columns: list[KanbanColumn]
    summary: dict


class ActivityCreate(BaseModel):
    """R10 Base 对齐：18 项推进清单 + 六维评级（progress/quality/gate_hit 由 service 派生，不接受传入）。"""

    model_config = {"extra": "forbid"}

    subject: str | None = Field(default=None, max_length=200)
    method: str
    # R13 沟通内容=话题多选（Base 对齐）：content 可选，留空时由勾选话题标签拼接（service 兜底）
    content: str | None = Field(default=None, max_length=2000)
    checklist: list[str] | None = Field(default=None, max_length=18)  # 字典 comm_checklist 项码
    rating_urgency: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_funding: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_decision: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_company: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_product: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_personal: str | None = Field(default=None, pattern="^[ABC]?$")
    quality: str | None = Field(default=None, pattern="^[ABC]?$")  # R13 跟单质量：手动填写（Base 公式已内置未启用）
    strategy: str | None = Field(default=None, max_length=500)  # 应对策略
    next_step: str | None = Field(default=None, max_length=500)  # 下一步工作（Base 对齐）
    occurred_at: datetime | None = None
    next_at: datetime | None = None
    customer_id: int | None = None
    contact_id: int | None = None
    contact_ids: list[int] | None = None  # R11：沟通对象多选（Base 跟进.沟通对象）
    opportunity_id: int | None = None
    template_id: int | None = None


class ActivityUpdate(BaseModel):
    """R13：跟进记录可编辑（销售名下本人的记录；派生分由 service 重算）。"""

    model_config = {"extra": "forbid"}

    method: str | None = None
    content: str | None = Field(default=None, max_length=2000)
    checklist: list[str] | None = None
    rating_urgency: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_funding: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_decision: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_company: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_product: str | None = Field(default=None, pattern="^[ABC]?$")
    rating_personal: str | None = Field(default=None, pattern="^[ABC]?$")
    quality: str | None = Field(default=None, pattern="^[ABC]?$")  # R13 手动填写
    strategy: str | None = Field(default=None, max_length=500)
    next_step: str | None = Field(default=None, max_length=500)
    occurred_at: datetime | None = None
    next_at: datetime | None = None
    contact_ids: list[int] | None = None


class ActivityOut(BaseModel):
    id: int
    subject: str | None
    method: str
    content: str
    checklist: list | None = None
    new_topics: list | None = None  # R16：本轮新增话题（= 本条 − 该客户更早记录并集），列表展示用
    rating_urgency: str | None = None
    rating_funding: str | None = None
    rating_decision: str | None = None
    rating_company: str | None = None
    rating_product: str | None = None
    rating_personal: str | None = None
    progress: int = 0  # 派生：勾选数（跟单进度/20）
    quality: str | None = None  # 派生：A/B/C（跟单质量）
    gate_hit: bool = False  # 转商机闸门命中
    strategy: str | None = None
    next_step: str | None = None
    occurred_at: LocalDateTime
    next_at: LocalDateTime | None
    customer_id: int | None
    customer_name: str | None = None  # 黑盒 BUG-011：跟进日程/工作台显示跟进对象
    contact_id: int | None
    contact_ids: list | None = None  # R11：沟通对象多选
    contact_names: list | None = None  # R11：富化 [name,...]
    opportunity_id: int | None
    template_id: int | None
    owner_id: int
    owner_name: str | None = None  # R13 Base 跟进表「跟单人」列
    created_at: LocalDateTime
    updated_at: LocalDateTime  # R13 Base 跟进表「修改日期」列

    model_config = {"from_attributes": True}
