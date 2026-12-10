"""模型包：import 本包即注册全部表（Alembic / create_all 依赖）。"""

from app.models.automation import CrmAutomationRule, CrmAutomationRun, CrmNotification, CrmScheduledAction
from app.models.customer import CrmContact, CrmCustomer
from app.models.lead import CrmLead
from app.models.opportunity import CrmActivity, CrmOpportunity
from app.models.order import CrmDelivery, CrmOrder
from app.models.product import CrmProduct
from app.models.sys import SysAuditLog, SysDictOption, SysRole, SysRolePermission, SysUser
from app.models.template import CrmActionTemplate, CrmDocNumberRule

__all__ = [
    "SysUser",
    "SysRole",
    "SysRolePermission",
    "SysDictOption",
    "SysAuditLog",
    "CrmLead",
    "CrmCustomer",
    "CrmContact",
    "CrmOpportunity",
    "CrmActivity",
    "CrmProduct",
    "CrmOrder",
    "CrmDelivery",
    "CrmActionTemplate",
    "CrmDocNumberRule",
    "CrmAutomationRule",
    "CrmAutomationRun",
    "CrmNotification",
    "CrmScheduledAction",
]
