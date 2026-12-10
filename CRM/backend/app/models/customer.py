"""客户与联系人（02 文档 §3.2/§3.3）。R10 Base 对齐：画像标签/主营业务/面向群体/部门。"""

from datetime import date

from sqlalchemy import JSON, BigInteger, Boolean, Date, Integer, Numeric, String, Text
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmCustomer(Base, TimestampMixin):
    __tablename__ = "crm_customers"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(200), nullable=False, index=True)
    source: Mapped[str | None] = mapped_column(String(60), nullable=True)  # 字典 customer_source
    industry: Mapped[str | None] = mapped_column(String(60), nullable=True)  # 字典 industry
    grade: Mapped[str | None] = mapped_column(String(1), nullable=True)  # A/B/C/D
    status: Mapped[str] = mapped_column(String(20), nullable=False, default="active")  # active/lost/frozen
    customer_type: Mapped[str] = mapped_column(String(10), nullable=False, default="company")
    area: Mapped[float | None] = mapped_column(Numeric(12, 2), nullable=True)
    employee_count: Mapped[int | None] = mapped_column(Integer, nullable=True)
    wechat: Mapped[str | None] = mapped_column(String(64), nullable=True)
    phone: Mapped[str | None] = mapped_column(String(30), nullable=True)
    address: Mapped[str | None] = mapped_column(String(300), nullable=True)
    website: Mapped[str | None] = mapped_column(String(500), nullable=True)  # 官方网址（Base 对齐）
    profile_tags: Mapped[list | None] = mapped_column(JSON, nullable=True)  # 客户方特征（字典 customer_profile，如 ["c1_1","c5_3"]）
    main_business: Mapped[str | None] = mapped_column(String(200), nullable=True)  # 主营业务（Base 对齐）
    target_group: Mapped[str | None] = mapped_column(String(200), nullable=True)  # 面向群体（Base 对齐）
    remark: Mapped[str | None] = mapped_column(Text, nullable=True)
    is_oem: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    updated_by: Mapped[int | None] = mapped_column(BigInteger, nullable=True)  # 最后修改人（R11：管理员可见谁改的）
    owner_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    created_by: Mapped[int] = mapped_column(BigInteger, nullable=False)


class CrmContact(Base, TimestampMixin):
    __tablename__ = "crm_contacts"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    customer_id: Mapped[int] = mapped_column(BigInteger, nullable=False, index=True)
    name: Mapped[str] = mapped_column(String(100), nullable=False)
    phone: Mapped[str | None] = mapped_column(String(30), nullable=True)
    wechat: Mapped[str | None] = mapped_column(String(64), nullable=True)
    title: Mapped[str | None] = mapped_column(String(100), nullable=True)
    role: Mapped[str | None] = mapped_column(String(30), nullable=True)  # 字典 contact_role（Base「身份」：决策人/负责人/经办人/影响人）
    dept: Mapped[str | None] = mapped_column(String(60), nullable=True)  # 部门（字典 contact_dept，Base 8 项）
    gender: Mapped[str | None] = mapped_column(String(1), nullable=True)
    birthday: Mapped[date | None] = mapped_column(Date, nullable=True)
    is_primary: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    profile_tags: Mapped[list | None] = mapped_column(JSON, nullable=True)  # 联系人特征（字典 contact_profile，如 ["t1_1","t10_3"]）
    # R11 Base 对齐：客户↔联系人 多对多——主归属 customer_id 不变（权限/查询主干），
    # extra_customer_ids 记录兼职/关联企业等辅助归属（联系人可属多个客户主体）。
    extra_customer_ids: Mapped[list | None] = mapped_column(JSON, nullable=True)
    remark: Mapped[str | None] = mapped_column(String(500), nullable=True)
    created_by: Mapped[int | None] = mapped_column(BigInteger, nullable=True)  # R13：创建人（联系人表列，schema_sync 自补）
