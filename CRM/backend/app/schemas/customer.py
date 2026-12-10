"""客户与联系人模型。"""

from datetime import date, datetime

from app.schemas.common import LocalDateTime
from app.services.validators import validate_phone
from pydantic import BaseModel, Field, field_validator


class CustomerCreate(BaseModel):
    model_config = {"extra": "forbid"}  # 黑盒 BUG-10：未声明字段拒绝而非静默丢弃

    name: str = Field(min_length=1, max_length=200)
    source: str | None = None
    industry: str | None = None
    grade: str | None = Field(default=None, pattern="^[ABCD]$")
    customer_type: str = Field(default="company", pattern="^(company|personal)$")
    area: float | None = None
    employee_count: int | None = Field(default=None, ge=0, le=10_000_000)
    wechat: str | None = None
    phone: str | None = Field(
        default=None,
        pattern=r"^(?:1[3-9]\d{9}|0\d{2,3}-?\d{7,8}(-\d{1,5})?|[48]00-?\d{3,4}-?\d{3,4})$",
        description="电话格式不正确（支持手机号、座机（可含分机）、400/800 号码）",
    )  # R12 缺陷A：后端格式校验兜底，前端漏检时 422 明确报错而非静默
    address: str | None = None
    website: str | None = Field(default=None, max_length=500)  # 官方网址（Base 对齐）
    profile_tags: list[str] | None = None  # 客户方特征（字典 customer_profile）
    main_business: str | None = Field(default=None, max_length=200)  # 主营业务（Base 对齐）
    target_group: str | None = Field(default=None, max_length=200)  # 面向群体（Base 对齐）
    remark: str | None = None
    is_oem: bool = False

    @field_validator("name")
    @classmethod
    def _name_not_blank(cls, v: str) -> str:
        if not v.strip():
            raise ValueError("名称不能全是空白")
        return v.strip()

    @field_validator("phone")
    @classmethod
    def _phone_format(cls, v: str | None) -> str | None:
        return validate_phone(v)  # 黑盒 CUST-01：客户电话格式校验

    @field_validator("employee_count")
    @classmethod
    def _emp_nonneg(cls, v: int | None) -> int | None:
        if v is not None and v < 0:
            raise ValueError("员工数不能为负")
        return v


class CustomerUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=200)
    source: str | None = None
    industry: str | None = None
    grade: str | None = Field(default=None, pattern="^[ABCD]$")
    status: str | None = Field(default=None, pattern="^(active|lost|frozen)$")
    customer_type: str | None = Field(default=None, pattern="^(company|personal)$")
    area: float | None = None
    employee_count: int | None = Field(default=None, ge=0, le=10_000_000)
    wechat: str | None = None
    phone: str | None = None
    address: str | None = None
    website: str | None = Field(default=None, max_length=500)
    profile_tags: list[str] | None = None  # 客户方特征（字典 customer_profile）
    main_business: str | None = Field(default=None, max_length=200)
    target_group: str | None = Field(default=None, max_length=200)
    remark: str | None = None
    is_oem: bool | None = None

    @field_validator("phone")
    @classmethod
    def _phone_format(cls, v: str | None) -> str | None:
        return validate_phone(v)  # 黑盒 CUST-01：客户电话格式校验


class CustomerOut(BaseModel):
    id: int
    name: str
    source: str | None
    industry: str | None
    grade: str | None
    status: str
    customer_type: str
    area: float | None
    employee_count: int | None
    wechat: str | None
    phone: str | None
    address: str | None
    website: str | None = None  # 官方网址（Base 对齐）
    profile_tags: list | None = None  # 客户方特征（Base 对齐）
    main_business: str | None = None  # 主营业务（Base 对齐）
    target_group: str | None = None  # 面向群体（Base 对齐）
    remark: str | None
    is_oem: bool
    owner_id: int
    created_by: int
    created_at: LocalDateTime
    updated_at: LocalDateTime

    model_config = {"from_attributes": True}


class CustomerContactBrief(BaseModel):
    """R13：列表「联系人」列的轻量联系人（可点击弹详情）。"""

    id: int
    name: str
    is_primary: bool = False  # R13：主联系人加粗展示


class CustomerListItem(CustomerOut):
    """列表瘦身（03 §5.4）：附带统计数。R13：联系人轻量列表（id+name）供点击弹详情。"""

    contacts: list[CustomerContactBrief] = Field(default_factory=list)
    contact_count: int = 0
    open_opp_count: int = 0
    total_amount: float = 0
    owner_name: str | None = None  # R13：拓单人（平铺列）
    updated_by_name: str | None = None  # R13：修改人（平铺列）
    follow_count: int = 0  # R13：跟进列
    last_follow_at: datetime | None = None  # R13：最近跟进时间
    order_count: int = 0  # R13：订单列
    delivery_count: int = 0  # R13：交付列
    opp_amount: float = 0  # R13：进行中商机金额合计
    opp_amounts: list = Field(default_factory=list)  # R13：逐条商机金额（每条对应一条商机）
    order_nos: list = Field(default_factory=list)  # R13：订单编号（订单列展示）
    order_ids: list = Field(default_factory=list)  # R13：与编号配对的订单 id（点击直开单条详情）


class ContactCreate(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    phone: str | None = None
    wechat: str | None = None
    title: str | None = None
    role: str | None = None
    dept: str | None = Field(default=None, max_length=60)  # 部门（字典 contact_dept，Base 8 项）
    gender: str | None = Field(default=None, pattern="^[MF]?$")
    birthday: date | None = None
    is_primary: bool = False
    profile_tags: list[str] | None = None  # 联系人特征（字典 contact_profile）
    extra_customer_ids: list[int] | None = None  # R11：辅助归属客户（多对多轻量实现）
    remark: str | None = None

    @field_validator("phone")
    @classmethod
    def _phone_format(cls, v: str | None) -> str | None:
        return validate_phone(v)  # 黑盒 CUST-01：联系人电话格式校验


class ContactCreateWithCustomer(ContactCreate):
    """R13：独立新建联系人（表单选关联客户）。"""

    customer_id: int


class ContactUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=100)
    phone: str | None = None
    wechat: str | None = None
    title: str | None = None
    role: str | None = None
    dept: str | None = Field(default=None, max_length=60)
    gender: str | None = Field(default=None, pattern="^[MF]?$")
    birthday: date | None = None
    is_primary: bool | None = None
    profile_tags: list[str] | None = None
    extra_customer_ids: list[int] | None = None
    remark: str | None = None

    @field_validator("phone")
    @classmethod
    def _phone_format(cls, v: str | None) -> str | None:
        return validate_phone(v)  # 黑盒 CUST-01：联系人电话格式校验


class ContactOut(BaseModel):
    id: int
    customer_id: int
    name: str
    phone: str | None
    wechat: str | None
    title: str | None
    role: str | None
    dept: str | None = None  # 部门（Base 对齐）
    gender: str | None
    birthday: date | None
    is_primary: bool
    profile_tags: list | None = None  # 联系人特征（Base 对齐）
    extra_customer_ids: list[int] | None = None  # R11：辅助归属
    customer_names: dict | None = None  # R11：{customer_id: name} 富化（独立联系人页展示多归属）
    remark: str | None
    created_at: datetime | None = None  # R13：详情弹窗「创建日期」（Base 对齐）
    updated_at: datetime | None = None  # R13：详情弹窗「修改日期」
    created_by_name: str | None = None  # R13：创建人（联系人表列）
    follow_count: int = 0  # R13：跟进次数（作为沟通对象的跟进记录数）
    last_follow_at: datetime | None = None  # R13：最近跟进时间

    model_config = {"from_attributes": True}


class TransferRequest(BaseModel):
    new_owner_id: int
    with_related: bool = True  # 连带转移其下机会/订单归属
