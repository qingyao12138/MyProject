"""产品与订单相关模型。"""

from datetime import date, datetime

from app.schemas.common import LocalDateTime
from pydantic import BaseModel, Field, field_validator, model_validator


class ProductCreate(BaseModel):
    name: str = Field(min_length=1, max_length=200)
    code: str = Field(min_length=1, max_length=50)
    description: str | None = None
    ptype: str = Field(default="standard", pattern="^(standard|service|custom)$")
    status: str = Field(default="on_sale", pattern="^(on_sale|off_sale)$")
    sale_price: float = Field(default=0, ge=0)
    cost_price: float = Field(default=0, ge=0)
    stock: int = Field(default=0, ge=0)

    @model_validator(mode="after")
    def _sale_not_below_cost(self):
        # 黑盒 PROD-01：销售价低于成本价（价格倒挂）直接拦截，防止亏本报价入库
        if self.cost_price > 0 and self.sale_price < self.cost_price:
            raise ValueError("销售价不能低于成本价（价格倒挂），请修正后再保存")
        return self


class ProductUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=200)
    code: str | None = Field(default=None, min_length=1, max_length=50)
    description: str | None = None
    ptype: str | None = Field(default=None, pattern="^(standard|service|custom)$")
    status: str | None = Field(default=None, pattern="^(on_sale|off_sale)$")
    sale_price: float | None = Field(default=None, ge=0)
    cost_price: float | None = Field(default=None, ge=0)
    stock: int | None = Field(default=None, ge=0)


class ProductOut(BaseModel):
    id: int
    name: str
    code: str
    description: str | None
    ptype: str
    status: str
    sale_price: float
    cost_price: float
    stock: int
    order_ids: list | None = None  # R13 关联订单（含明细）
    order_nos: list | None = None  # R13 关联订单编号
    created_at: LocalDateTime
    updated_at: LocalDateTime

    model_config = {"from_attributes": True}


class OrderProductIn(BaseModel):
    """订单产品明细（R11 多对多）。"""

    product_id: int
    quantity: int = Field(default=1, ge=1, le=1_000_000)
    price: float | None = Field(default=None, ge=0, le=1e10)  # 成交单价快照，空=按产品售价


class OrderProductOut(BaseModel):
    product_id: int
    product_name: str | None = None
    quantity: int
    price: float | None = None

    model_config = {"from_attributes": True}


class OrderCreate(BaseModel):
    customer_id: int
    contact_id: int | None = None
    opportunity_id: int | None = None
    product_id: int  # 主产品（兼容单产品路径；与 products 二选一，同时给以 products 为准）
    quantity: int = Field(default=1, ge=1, le=1_000_000)  # 黑盒 BUG-1：数值上限
    amount_before: float = Field(default=0, ge=0, le=1e10)  # 折前
    amount_after: float = Field(default=0, ge=0, le=1e10)  # 折后（成交额）
    # R10 Base 对齐：合同/收款三口径（待收=合同−收款，动态计算）
    contract_amount: float | None = Field(default=None, ge=0, le=1e10)  # 合同总额；缺省取折后
    received_amount: float = Field(default=0, ge=0, le=1e10)  # 收款金额
    # R11 Base 对齐：多产品明细（订单「关联产品」多对多）；传入时覆盖 product_id/quantity
    products: list[OrderProductIn] | None = None
    order_date: date | None = None
    won_at: datetime | None = None  # R13 赢单日期（新建订单必填项，商机带出/手填）
    remark: str | None = None

    @field_validator("amount_before", "amount_after", "contract_amount", "received_amount", check_fields=False)
    @classmethod
    def _two_decimals(cls, v: float | None) -> float | None:
        if v is not None and round(v, 2) != v:
            raise ValueError("金额最多两位小数")
        return v

    @model_validator(mode="after")
    def _check_amounts(self):
        # 仅当折前/折后都显式传入才比较（缺省由 create_order 按售价联动，黑盒 BUG-12）
        if (
            "amount_before" in self.model_fields_set
            and "amount_after" in self.model_fields_set
            and self.amount_after > self.amount_before
        ):
            raise ValueError("折后金额不能高于折前金额")
        # 黑盒 ORD-01：折后金额（成交额）必须大于 0，防止 0 元单卡死在待支付
        if "amount_after" in self.model_fields_set and self.amount_after <= 0:
            raise ValueError("折后金额必须大于 0 元")
        return self


class OrderUpdate(BaseModel):
    """paid 后仅备注/协同人/收款金额可改（service 校验，03 §3.6）。"""

    contact_id: int | None = None
    quantity: int | None = Field(default=None, ge=1, le=1_000_000)
    amount_before: float | None = Field(default=None, ge=0, le=1e10)
    amount_after: float | None = Field(default=None, ge=0, le=1e10)
    contract_amount: float | None = Field(default=None, ge=0, le=1e10)
    received_amount: float | None = Field(default=None, ge=0, le=1e10)
    order_date: date | None = None
    collaborators: list[int] | None = None
    remark: str | None = None


class OrderOut(BaseModel):
    id: int
    order_no: str
    opportunity_id: int | None
    customer_id: int
    customer_name: str | None = None  # 黑盒 BUG-005：列表/详情展示客户
    contact_id: int | None
    product_id: int
    product_name: str | None = None  # 黑盒 BUG-005：列表/详情展示产品
    quantity: int
    amount_before: float
    amount_after: float
    contract_amount: float = 0  # 合同总额（Base 对齐）
    received_amount: float = 0  # 收款金额（Base 对齐）
    receivable: float = 0  # 待收金额 = 合同总额 − 收款金额（动态计算，Base 公式等价）
    products: list[OrderProductOut] = []  # R11：多产品明细（含主产品）
    order_date: date
    pay_status: str
    paid_at: LocalDateTime | None
    owner_id: int
    owner_name: str | None = None  # R13 富化：订单负责人（无关联商机时兼作赢单人）
    category: str = "pioneer"  # pioneer 开荒/repurchase 复购（创建时自动判定）
    opportunity_name: str | None = None  # R13 关联商机富化
    won_by_name: str | None = None  # R13 赢单人（关联商机的负责人，无则订单负责人）
    won_at: LocalDateTime | None = None  # R13 赢单日期（关联商机赢单时间，无则订单创建时间）
    delivery_id: int | None = None  # R13 关联交付富化
    delivery_status: str | None = None  # R13 交付状态（pending/delivering/delivered/cancelled）
    contract_file: str | None = None  # R13 合同附件文件名
    collaborators: list | None
    remark: str | None
    created_by: int
    created_at: LocalDateTime
    updated_at: LocalDateTime

    model_config = {"from_attributes": True}


class PayRequest(BaseModel):
    """R20：支付方式已删除，标记支付只需（可选）支付时间。"""

    paid_at: datetime | None = None
