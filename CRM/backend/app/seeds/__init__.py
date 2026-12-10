"""种子数据（02 §7）：admin 账号、字典选项、编号规则、四条内置自动化规则。幂等注入。"""

from sqlalchemy.orm import Session

from app.core.security import hash_password
from app.core.config import get_settings
from app.models.automation import CrmAutomationRule
from app.models.sys import SysDictOption, SysUser
from app.models.template import CrmDocNumberRule

# 字典种子清单（07 检查单第 4 项，初稿待评审确认）
DICT_SEEDS: dict[str, list[tuple[str, str]]] = {
    "lead_source": [
        ("referral", "转介绍"),
        ("cold_call", "电话开发"),
        ("exhibition", "展会"),
        ("website", "官网"),
        ("wechat_ads", "微信推广"),
        ("other", "其他"),
    ],
    "customer_source": [
        ("direct", "直客"),
        ("referral", "转介绍"),
        ("partner", "渠道"),
        ("exhibition", "展会"),
        ("cold_call", "电话开发"),
        ("website", "官网"),
        ("wechat_ads", "微信推广"),
        ("other", "其他"),
    ],
    "industry": [
        ("finance", "财税"),
        ("manufacturing", "制造"),
        ("retail", "商贸零售"),
        ("service", "服务"),
        ("construction", "建筑"),
        ("education", "教育"),
        ("medical", "医疗"),
        ("other", "其他"),
    ],
    "opp_stage": [
        ("initial_visit", "初访"),
        ("proposal", "方案"),
        ("quote", "报价"),
        ("negotiation", "谈判"),
    ],
    "touch_method": [
        ("phone", "电话"),
        ("wechat", "微信"),
        ("sms", "短信"),
        ("email", "邮件"),
        ("visit", "上门"),
        ("meeting", "会面"),
    ],
    "action_type": [
        ("phone_call", "电话"),
        ("visit", "拜访"),
        ("gift", "礼品"),
        ("proposal", "方案"),
        ("other", "其他"),
    ],
    "contact_role": [
        ("decision_maker", "决策人"),
        ("influencer", "影响者"),
        ("user", "使用者"),
        ("finance", "财务"),
        ("other", "其他"),
        # R10 Base 对齐（Base「身份」全集：决策人/负责人/经办人/影响人）
        ("owner", "负责人"),
        ("handler", "经办人"),
    ],
    # ---- R10 Base 业务逻辑对齐（2026-10-09 复核文档 §3/§4，选项原文含维度前缀）----
    "contact_dept": [
        ("gen_office", "总经办"),
        ("marketing", "市场/营销部"),
        ("branding", "品宣/企划部"),
        ("admin_hr", "行政/人事部"),
        ("it_ops", "信息/运维部"),
        ("sales", "销售部"),
        ("office", "办公室"),
        ("other", "其他"),
    ],
    "contact_title": [
        ("chairman", "董事长/总经理/校长"),
        ("vp", "副总/总监/院长"),
        ("manager", "经理/主任"),
        ("staff", "一般/员工"),
        ("bureau_chief", "厅局/正职"),
        ("bureau_deputy", "厅局/副职"),
        ("county", "县处/正副"),
        ("section", "科级/正副"),
        ("other", "其他"),
    ],
    "comm_checklist": [
        ("i1", "发展趋势"),
        ("i2", "产品性能"),
        ("i3", "利益买点"),
        ("i4", "独特价值"),
        ("i5", "操作流程"),
        ("i6", "询问价格"),
        ("i7", "经营状况"),
        ("i8", "同业刺激"),
        ("i9", "分析行业"),
        ("i10", "共同话题"),
        ("i11", "接触同行"),
        ("i12", "明确角色"),
        ("i13", "投入历史"),
        ("i14", "发出邀约"),
        ("i15", "设计方案"),  # 转商机闸门条件①
        ("i16", "商务谈判"),
        ("i17", "询问售后"),
        ("i18", "签约收款"),
    ],
    # R13 九维画像（用户 2026-10-13 四图核对，43 项；Base 同款 N.M 前缀编码）
    "customer_profile": [
        ("c1_1", "1.1行业头部"), ("c1_2", "1.2细分冠军"), ("c1_3", "1.3专精特新"), ("c1_4", "1.4小微玩家"),
        ("c2_1", "2.1高速增长"), ("c2_2", "2.2稳步发展"), ("c2_3", "2.3停滞不前"), ("c2_4", "2.4转型阵痛"),
        ("c3_1", "3.1技术领先"), ("c3_2", "3.2渠道领先"), ("c3_3", "3.3品牌溢价"), ("c3_4", "3.4成本优势"), ("c3_5", "3.5协同优势"),
        ("c4_1", "4.1重资产"), ("c4_2", "4.2轻资产"),
        ("c5_1", "5.1信用优良"), ("c5_2", "5.2信用一般"), ("c5_3", "5.3信用存疑"),
        ("c6_1", "6.1果断型"), ("c6_2", "6.2犹豫型"), ("c6_3", "6.3民主型"), ("c6_4", "6.4保守型"),
        ("c7_1", "7.1预算充足·决策链短"), ("c7_2", "7.1预算充足·决策链长"), ("c7_3", "7.2预算有限·决策链短"), ("c7_4", "7.2预算有限·决策链长"),
        ("c8_1", "8.1服务半径（本地）"), ("c8_2", "8.1服务半径（跨区域）"),
        ("c8_3", "8.2服务响应（及时）"), ("c8_4", "8.2服务响应（滞后）"),
        ("c8_5", "8.3服务深度（全面）"), ("c8_6", "8.3服务深度（浅层）"),
        ("c8_7", "8.4服务成本（超值）"), ("c8_8", "8.4服务成本（偏高）"),
        ("c9_1", "9.1价格敏感（高）"), ("c9_2", "9.2价格敏感（中）"), ("c9_3", "9.3价格敏感（低）"),
        ("c9_4", "9.4交付标准（严格）"), ("c9_5", "9.4交付标准（宽松）"),
        ("c9_6", "9.5增值期待（高）"), ("c9_7", "9.5增值期待（低）"),
        ("c9_8", "9.6合作历史（有）"), ("c9_9", "9.6合作历史（无）"),
    ],
    "contact_profile": [
        ("t1_1", "1.1务实落地型"),
        ("t1_2", "1.2理想主义型"),
        ("t2_1", "2.1原则性极强"),
        ("t2_2", "2.2灵活变通型"),
        ("t3_1", "3.1风险厌恶型"),
        ("t3_2", "3.2敢于担责型"),
        ("t4_1", "4.1直来直去型"),
        ("t4_2", "4.2谨慎内敛型"),
        ("t5_1", "5.1强势主导型"),
        ("t5_2", "5.2温和被动型"),
        ("t6_1", "6.1理性思辨型"),
        ("t6_2", "6.2感性共情型"),
        ("t7_1", "7.1学习意愿强"),
        ("t7_2", "7.2思维固化型"),
        ("t8_1", "8.1高效干练型"),
        ("t8_2", "8.2审慎拖延型"),
        ("t9_1", "9.1短期功利型"),
        ("t9_2", "9.2长期合作型"),
        ("t10_1", "10.1看重个人型"),
        ("t10_2", "10.2追求团队型"),
        ("t10_3", "10.3专业成就型"),
    ],
    "delivery_stage": [
        ("waiting", "等待分配"),
        ("starting", "启动工作"),
        ("collecting", "收集资料"),
        ("executing", "正在执行"),
        ("first_result", "首轮结果"),
        ("re_result", "再次结果"),
        ("agreed", "约定结果"),
        ("confirmed", "客户确认"),
        ("long_term", "长效运营"),
        ("after_sales", "售后维护"),
    ],
    "rating_grade": [
        ("A", "A级"),
        ("B", "B级"),
        ("C", "C级"),
    ],
}

# R10 追加到既有字典的 Base 选项（幂等合并，不覆盖线上既有取值）
DICT_EXTRA_SEEDS: dict[str, list[tuple[str, str]]] = {
    "customer_source": [
        ("online_lead", "线上引流"),
        ("social_activity", "社交活动"),
        ("client_intro", "客户介绍"),
        ("sea_pick", "公海挑选"),
    ],
    "industry": [
        ("gov_enterprise", "政事企服"),
        ("public_utility", "公共事业"),
        ("consumer_service", "消费服务"),
        ("healthcare", "健康医疗"),
        ("finance_related", "金融相关"),
        ("culture_tourism", "文旅酒店"),
        ("consumer_mfg", "消费制造"),
        ("industrial_mfg", "工业制造"),
    ],
    "touch_method": [
        ("social_activity", "社交活动"),
        ("other_method", "其他方式"),
    ],
}


# 编号规则种子（02 §7）：order: HTBZ / delivery: JF，按月重置
DOC_NUMBER_SEEDS = [
    {"doc_type": "order", "prefix": "HTBZ", "date_format": "%Y%m%d", "reset_rule": "month",
     "remark": "订单编号，按月重置"},
    {"doc_type": "delivery", "prefix": "JF", "date_format": "%Y%m%d", "reset_rule": "month",
     "remark": "交付编号，按月重置"},
]

# 内置自动化规则（R14 用户定稿：只保留两条，其余自动化以后按需用代码实现）。
# is_builtin：可停用不可从前端删除。
AUTOMATION_SEEDS = [
    {
        "name": "客户超时未跟进提醒",
        "trigger": {"type": "no_followup", "table": "crm_customers", "days": 7},
        "condition": None,
        "action": [
            {
                "type": "notify",
                "to": ["owner", "manager"],
                "ntype": "customer_stale",
                "title": "客户「${record.name}」已超过 7 天无跟进记录，请及时跟进",
                "link": "/customers",
            }
        ],
        "remark": "客户连续一周没有跟进记录时，提醒归属销售及其分管主管；仍未跟进的每满一周再提醒一次（每日 08:30 扫描）",
    },
    {
        "name": "权限变更提醒",
        "trigger": {"type": "record_updated", "table": "sys_user_permissions"},
        "condition": None,
        "action": [
            {
                "type": "notify",
                "to": "self",
                "ntype": "permission_change",
                "title": "${extra.operator}调整了你的权限",
                "body": "${extra.detail}",
                "link": "/",
            }
        ],
        "remark": "管理员开通或关闭某用户的权限点时，立即通知该用户并附开通/关闭明细",
    },
]


def _ensure_builtin_roles(db: Session) -> None:
    """R15：内置角色入库（幂等）。

    - 角色不存在则建；已存在不动（管理员可能已改名/停用）；
    - 仅当该角色一条权限行都没有时才写入代码模板快照——已有行视为管理员编辑过，不覆盖。
    """
    from app.models.sys import SysRole, SysRolePermission
    from app.services.perm_defs import BUILTIN_ROLES, flatten_template

    for item in BUILTIN_ROLES:
        role = db.query(SysRole).filter(SysRole.code == item["code"]).first()
        if role is None:
            role = SysRole(
                code=item["code"], name=item["name"], description=item["description"],
                is_builtin=True, is_locked=item["is_locked"], is_active=True, sort=item["sort"],
            )
            db.add(role)
            db.flush()
        has_rows = db.query(SysRolePermission).filter(SysRolePermission.role_id == role.id).count() > 0
        if not has_rows:
            for perm_key, scope in flatten_template(item["code"]).items():
                db.add(SysRolePermission(role_id=role.id, perm_key=perm_key, scope=scope))


def run_seeds(db: Session) -> None:
    settings = get_settings()

    # R15：角色库（必须先于用户，保证 admin 角色的存在）
    _ensure_builtin_roles(db)
    # 初始管理员
    if not db.query(SysUser).filter(SysUser.username == settings.ADMIN_USERNAME).first():
        db.add(
            SysUser(
                username=settings.ADMIN_USERNAME,
                password_hash=hash_password(settings.ADMIN_PASSWORD),
                name=settings.ADMIN_NAME,
                role="admin",
                is_active=True,
            )
        )

    # 字典选项（R10：DICT_EXTRA_SEEDS 幂等追加到既有字典尾部，不覆盖——按 dict_type 拼接而非 dict 合并）
    all_dict_types = set(DICT_SEEDS) | set(DICT_EXTRA_SEEDS)
    for dict_type in all_dict_types:
        options = DICT_SEEDS.get(dict_type, []) + DICT_EXTRA_SEEDS.get(dict_type, [])
        existing_values = {
            v for (v,) in db.query(SysDictOption.value)
            .filter(SysDictOption.dict_type == dict_type).all()
        }
        for sort, (value, label) in enumerate(options):
            if value in existing_values:
                continue
            db.add(
                SysDictOption(dict_type=dict_type, value=value, label=label, sort=sort, is_active=True)
            )

    # 编号规则
    for rule in DOC_NUMBER_SEEDS:
        if not db.query(CrmDocNumberRule).filter(CrmDocNumberRule.doc_type == rule["doc_type"]).first():
            db.add(CrmDocNumberRule(seq_start=1, current_seq=0, current_period="", enabled=True, **rule))

    # 内置自动化规则（is_builtin=1：不可删、trigger 不可改、可停用）
    # R10：内置规则存在时以种子的 action 为准做升级（R1 补提单人/提单日期/阶段带入），
    # 保留用户设置的启停状态；trigger/condition 变化不覆盖（内置规则 trigger 本就锁定）。
    for rule in AUTOMATION_SEEDS:
        existing_rule = db.query(CrmAutomationRule).filter(CrmAutomationRule.name == rule["name"]).first()
        if existing_rule is None:
            db.add(
                CrmAutomationRule(
                    name=rule["name"],
                    trigger=rule["trigger"],
                    condition=rule["condition"],
                    action=rule["action"],
                    remark=rule["remark"],
                    is_builtin=True,
                    is_active=True,
                )
            )
        elif existing_rule.is_builtin:
            existing_rule.action = rule["action"]
            existing_rule.remark = rule["remark"]

    db.commit()

    # 黑盒 R5 缺陷O：演示账号开关（默认关；线上需要多角色演示时 .env 设 DEMO_ACCOUNTS=true）
    if settings.DEMO_ACCOUNTS:
        from app.core.security import hash_password as _hash
        from app.seeds.demo_data import DEMO_PASSWORD, SALES_TEAM

        for username, name, role in SALES_TEAM:
            if not db.query(SysUser).filter(SysUser.username == username).first():
                db.add(SysUser(
                    username=username, password_hash=_hash(DEMO_PASSWORD),
                    name=name, role=role, is_active=True,
                ))
        db.commit()
