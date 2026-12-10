"""线索与转化相关模型。"""

from datetime import date

from app.schemas.common import LocalDateTime
from app.schemas.customer import ContactCreate, CustomerCreate
from app.services.validators import validate_phone
from pydantic import BaseModel, Field, field_validator, model_validator


class LeadCreate(BaseModel):
    name: str = Field(min_length=1, max_length=200)
    source: str | None = None
    phone: str | None = Field(default=None, max_length=30)
    customer_type: str | None = Field(default=None, pattern="^(company|personal)?$")
    # R11：对齐客户建档（转化时预填带入）
    main_business: str | None = Field(default=None, max_length=200)
    website: str | None = Field(default=None, max_length=500)
    address: str | None = Field(default=None, max_length=300)
    remark: str | None = Field(default=None, max_length=500)

    @field_validator("phone")
    @classmethod
    def _phone_format(cls, v: str | None) -> str | None:
        return validate_phone(v)  # 黑盒 LEAD-01：电话格式校验


class LeadUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=200)
    source: str | None = None
    phone: str | None = Field(default=None, max_length=30)
    customer_type: str | None = Field(default=None, pattern="^(company|personal)?$")
    main_business: str | None = Field(default=None, max_length=200)
    website: str | None = Field(default=None, max_length=500)
    address: str | None = Field(default=None, max_length=300)
    remark: str | None = Field(default=None, max_length=500)
    status: str | None = Field(default=None, pattern="^(new|working)$")  # converted/invalid 走动作端点

    @field_validator("phone")
    @classmethod
    def _phone_format(cls, v: str | None) -> str | None:
        return validate_phone(v)  # 黑盒 LEAD-01：电话格式校验


class LeadOut(BaseModel):
    id: int
    name: str
    source: str | None
    status: str
    phone: str | None
    wechat: str | None  # R11：历史数据兼容输出，界面已弃用
    customer_type: str | None
    main_business: str | None = None
    website: str | None = None
    address: str | None = None
    remark: str | None
    converted_customer_id: int | None
    converted_contact_id: int | None
    owner_id: int
    owner_name: str | None = None  # 黑盒 LEAD-05：列表展示归属人
    created_by: int
    created_at: LocalDateTime
    updated_at: LocalDateTime

    model_config = {"from_attributes": True}


class LeadAssign(BaseModel):
    owner_id: int


class LeadInvalidate(BaseModel):
    reason: str = Field(min_length=1, max_length=300)


class ConvertCustomer(CustomerCreate):
    """R11：转化建档与「新建客户」完全同口径——直接继承 CustomerCreate
    （含 main_business/target_group/website/profile_tags 等全字段，修复转化时这些字段被精简 schema 静默丢弃的缺陷）。"""

    pass


class ConvertContact(ContactCreate):
    """R11：转化联系人与「新增联系人」同口径——继承 ContactCreate（含 dept/profile_tags/wechat/title）。"""

    pass


class LeadConvertRequest(BaseModel):
    customer: ConvertCustomer | None = None  # 合并模式可不传（黑盒 NEW-01）
    contact: ConvertContact | None = None
    create_opportunity: bool = False
    opportunity_name: str | None = Field(default=None, max_length=200)
    # R15：转化时同步建机会——以下字段与「新建机会」弹窗保持一致（customer_id 取新建客户，name 后端自动生成）
    amount: float | None = Field(default=None, ge=0, le=1e10)
    product_ids: list[int] | None = None
    priority: str | None = Field(default=None, pattern="^(high|medium|low)$")
    win_rate: int | None = Field(default=None, ge=0, le=100)
    expected_date: date | None = None
    actual_amount: float | None = Field(default=None, ge=0, le=1e10)
    actual_date: date | None = None
    lost_reason: str | None = Field(default=None, max_length=300)
    merge_into_customer_id: int | None = None  # 查重命中时合并到既有客户

    @model_validator(mode="after")
    def _check_mode(self):
        # 新建客户模式必须带 customer；合并模式不需要
        if self.merge_into_customer_id is None and self.customer is None:
            raise ValueError("新建客户模式必须提供 customer 信息")
        return self


class ConvertPreview(BaseModel):
    """查重建议：按 phone/wechat 匹配到的既有客户。"""

    matches: list[dict]
    suggestion: str  # "create_new" | "merge"


class LeadConvertResponse(BaseModel):
    customer_id: int
    contact_id: int | None
    opportunity_id: int | None
    lead: LeadOut
