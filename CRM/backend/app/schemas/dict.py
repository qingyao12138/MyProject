"""字典选项模型。"""

from pydantic import BaseModel, Field


class DictOptionOut(BaseModel):
    id: int
    dict_type: str
    value: str
    label: str
    sort: int
    is_active: bool

    model_config = {"from_attributes": True}


class DictOptionCreate(BaseModel):
    dict_type: str = Field(min_length=1, max_length=40)
    # 黑盒 BUG-013：存储值是前后端枚举码，只允许小写字母开头的英文/数字/下划线
    value: str = Field(
        min_length=1, max_length=60,
        pattern=r"^[a-z][a-z0-9_]*$",
    )
    label: str = Field(min_length=1, max_length=60)
    sort: int = 0
    is_active: bool = True


class DictOptionUpdate(BaseModel):
    label: str | None = Field(default=None, min_length=1, max_length=60)
    sort: int | None = None
    is_active: bool | None = None
