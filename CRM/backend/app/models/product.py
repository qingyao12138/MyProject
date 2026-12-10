"""产品库（02 文档 §3.6）。"""

from sqlalchemy import BigInteger, Integer, Numeric, String, Text
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, TimestampMixin


class CrmProduct(Base, TimestampMixin):
    __tablename__ = "crm_products"

    id: Mapped[int] = mapped_column(BigInteger().with_variant(Integer, "sqlite"), primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(200), nullable=False)
    code: Mapped[str] = mapped_column(String(50), nullable=False, unique=True)  # CP001
    description: Mapped[str | None] = mapped_column(Text, nullable=True)
    ptype: Mapped[str] = mapped_column(String(20), nullable=False, default="standard")  # standard/service/custom
    status: Mapped[str] = mapped_column(String(20), nullable=False, default="on_sale")
    sale_price: Mapped[float] = mapped_column(Numeric(12, 2), nullable=False, default=0)
    cost_price: Mapped[float] = mapped_column(Numeric(12, 2), nullable=False, default=0)
    stock: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
