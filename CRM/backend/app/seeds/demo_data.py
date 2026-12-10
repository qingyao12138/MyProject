"""演示数据（精简版）：清空业务数据，灌入总量约 100 条的拟真数据。

场景：GEO 系列管理软件（标准/黄金/旗舰版 + 服务）向中小企业销售的完整链路。
分布：产品 6 + 客户 22 + 联系人 26 + 线索 12 + 机会 14 + 跟进 12 + 订单 8 ≈ 100 条
用法（容器内）：python -m app.seeds.demo_data
"""

import random
from datetime import date, datetime, timedelta

from sqlalchemy import text

random.seed(2026)  # 可复现

SALES_TEAM = [
    ("zhangwei", "张伟", "sales"),
    ("lina", "李娜", "sales"),
    ("wangfang", "王芳", "ops"),
    ("chenjie", "陈杰", "manager"),
]
DEMO_PASSWORD = "Demo!2026"

CUSTOMERS = [
    # (名称, 行业, 等级, 来源, 员工数)
    ("陕西同鑫财税咨询有限公司", "finance", "A", "referral", 28),
    ("西安秦岭精密制造有限公司", "manufacturing", "A", "direct", 160),
    ("宝鸡鑫源机械加工有限公司", "manufacturing", "B", "exhibition", 85),
    ("西安丝路软件服务有限公司", "service", "A", "referral", 55),
    ("陕西信达医疗器械有限公司", "medical", "B", "partner", 72),
    ("榆林能源科技发展有限公司", "manufacturing", "A", "referral", 210),
    ("渭南宏达建材有限公司", "construction", "B", "cold_call", 65),
    ("西安优智教育科技有限公司", "education", "C", "wechat_ads", 32),
    ("汉中天汉电子商务有限公司", "retail", "C", "website", 26),
    ("铜川华源建材集团有限公司", "manufacturing", "A", "partner", 380),
    ("西安高新信息技术有限公司", "service", "A", "referral", 60),
    ("陕西博远财务咨询有限公司", "finance", "B", "cold_call", 18),
    ("西安未央医疗器械有限公司", "medical", "C", "exhibition", 30),
    ("陕西大秦人力资源有限公司", "service", "B", "direct", 42),
    ("陕西精工仪器仪表有限公司", "manufacturing", "B", "exhibition", 76),
    ("西安航天自动化设备有限公司", "manufacturing", "A", "partner", 145),
    ("陕西民生药业连锁有限公司", "medical", "A", "direct", 130),
    ("陕西通达物流有限公司", "service", "C", "cold_call", 55),
    ("陕西长安建筑工程有限公司", "construction", "A", "referral", 180),
    ("陕西秦风智能制造有限公司", "manufacturing", "A", "exhibition", 220),
    ("西安北辰信息技术有限公司", "service", "A", "website", 52),
    ("西安长安精密电子有限公司", "manufacturing", "B", "exhibition", 95),
]

# 联系人：每客户 1~2 个，(姓名, 职位, 角色, 性别)
CONTACT_POOL = [
    ("王磊", "总经理", "decision_maker", "M"),
    ("李娜", "财务总监", "finance", "F"),
    ("张强", "采购经理", "influencer", "M"),
    ("刘敏", "行政主管", "user", "F"),
    ("陈静", "IT负责人", "influencer", "F"),
    ("杨洋", "副总经理", "decision_maker", "M"),
    ("赵艳", "出纳", "finance", "F"),
    ("黄伟", "运营总监", "influencer", "M"),
]

PRODUCTS = [
    ("GEO管理软件标准版", "CP-GEO-STD", "standard", 12800, 3200, 100,
     "客户/订单/跟进基础模块，适合 5-20 人团队起步"),
    ("GEO管理软件黄金版", "CP-GEO-GOLD", "standard", 23800, 6800, 100,
     "标准版 + 自动化引擎 + 仪表盘 + 编号引擎"),
    ("GEO管理软件旗舰版", "CP-GEO-PRO", "standard", 39800, 12000, 100,
     "黄金版 + 多组织 + 开放API + 专属客服"),
    ("贴牌定制开发", "CP-OEM-DEV", "custom", 50000, 22000, 0,
     "按需定制模块与品牌贴牌，含 2 轮评审"),
    ("历史数据迁移服务", "CP-SVC-MIG", "service", 3000, 800, 0,
     "Excel/系统历史数据清洗迁移，含 1 次核对"),
    ("年度运维服务包", "CP-SVC-OPS", "service", 6800, 1500, 0,
     "全年技术支持 + 版本升级 + 驻场 2 次"),
]

LEAD_NAMES = [
    ("西安科创企业服务有限公司", "referral"),
    ("陕西绿能环保设备有限公司", "cold_call"),
    ("西安优才人力资源有限公司", "website"),
    ("陕西新丝路贸易有限公司", "exhibition"),
    ("西安未来医疗科技有限公司", "wechat_ads"),
    ("陕西秦艺装饰工程有限公司", "cold_call"),
    ("西安聚力管理咨询有限公司", "referral"),
    ("陕西天成电力设备有限公司", "exhibition"),
    ("西安简一大数据有限公司", "website"),
    ("陕西广济医药连锁有限公司", "referral"),
    ("西安远航软件有限公司", "cold_call"),
    ("陕西嘉禾农业科技有限公司", "wechat_ads"),
]

FOLLOWUP_TEXTS = [
    "电话沟通产品方案，客户对黄金版比较感兴趣，关注自动化能力",
    "微信发送产品资料和报价单，客户内部讨论中",
    "上门演示系统，现场演示了看板和自动交单流程，效果不错",
    "客户提出需要历史数据迁移，已介绍迁移服务包",
    "报价后客户压价，承诺申请折扣，下周回复",
    "客户对比竞品，重点强调我们的权限管控和审计留痕",
    "约下周三上门拜访，带案例材料",
]

LOST_REASONS = ["预算不足", "选择竞品", "项目暂停", "价格谈不拢"]


def run_demo(db) -> dict:
    from app.core.security import hash_password
    from app.models.customer import CrmContact, CrmCustomer
    from app.models.lead import CrmLead
    from app.models.opportunity import CrmActivity, CrmOpportunity
    from app.models.order import CrmDelivery, CrmOrder
    from app.models.product import CrmProduct
    from app.models.sys import SysUser
    from app.models.template import CrmDocNumberRule
    from app.services.delivery_service import auto_category
    from app.services.numbering import next_doc_no

    # ---- 1. 清空业务数据 + 测试用户 ----
    for table in ("crm_notifications", "crm_automation_runs", "crm_scheduled_actions",
                  "sys_audit_logs", "crm_activities", "crm_deliveries", "crm_orders",
                  "crm_opportunities", "crm_contacts", "crm_leads", "crm_customers",
                  "crm_products", "crm_action_templates"):
        db.execute(text(f"DELETE FROM {table}"))
    db.execute(text("DELETE FROM sys_users WHERE username != 'admin'"))
    admin = db.query(SysUser).filter_by(username="admin").first()
    admin.password_hash = hash_password("Admin!2026Crm")
    admin.name = "系统管理员"
    for rule in db.query(CrmDocNumberRule).all():
        rule.current_seq = 0
        rule.current_period = ""
    db.commit()

    # ---- 2. 团队 ----
    users = {"admin": admin}
    for username, name, role in SALES_TEAM:
        u = SysUser(username=username, password_hash=hash_password(DEMO_PASSWORD),
                    name=name, role=role, is_active=True)
        db.add(u)
        users[username] = u
    db.flush()
    sales_list = [users["zhangwei"], users["lina"], users["chenjie"]]

    # ---- 3. 产品（6） ----
    products = {}
    for name, code, ptype, sale, cost, stock, desc in PRODUCTS:
        p = CrmProduct(name=name, code=code, ptype=ptype, status="on_sale",
                       sale_price=sale, cost_price=cost, stock=stock, description=desc)
        db.add(p)
        products[code] = p
    db.flush()

    # ---- 4. 客户（22）+ 联系人（26） ----
    customers: list[CrmCustomer] = []
    for i, (name, industry, grade, source, emp) in enumerate(CUSTOMERS):
        owner = sales_list[i % len(sales_list)]
        c = CrmCustomer(
            name=name, source=source, industry=industry, grade=grade, status="active",
            customer_type="company", area=emp * 12, employee_count=emp,
            phone=f"029-88{100000 + i * 7}",
            address=f"西安市{i % 8 + 1}区科技路{i * 3 + 1}号",
            remark="" if i % 4 else "行业展会认识，沟通顺畅",
            is_oem=(i % 9 == 0),
            owner_id=owner.id, created_by=owner.id,
            created_at=datetime.now() - timedelta(days=random.randint(20, 180)),
        )
        db.add(c)
        customers.append(c)
    db.flush()

    contacts: list[CrmContact] = []
    for i, c in enumerate(customers):
        n = 1 if i >= 20 else (2 if i % 2 == 0 else 1)  # 共 26 个
        for j in range(n):
            cname, title, role, gender = CONTACT_POOL[(i * 2 + j) % len(CONTACT_POOL)]
            ct = CrmContact(
                customer_id=c.id, name=cname, title=title, role=role, gender=gender,
                phone=f"13{random.randint(100000000, 999999999)}",
                is_primary=(j == 0),
                birthday=date(1978 + (i + j) % 20, (i * 3 + j) % 12 + 1, (i + j * 5) % 28 + 1),
            )
            db.add(ct)
            contacts.append(ct)
    db.flush()

    # ---- 5. 线索（12） ----
    for i, (lname, source) in enumerate(LEAD_NAMES):
        status = ["new", "working", "converted", "invalid"][i % 4]
        owner = sales_list[i % len(sales_list)]
        lead = CrmLead(
            name=lname, source=source, status=status,
            phone=f"13{random.randint(100000000, 999999999)}",
            customer_type="company",
            remark=["官网留言咨询", "展会收的名片", "老客户转介绍", "电话开发获取"][i % 4],
            owner_id=owner.id, created_by=owner.id,
            created_at=datetime.now() - timedelta(days=random.randint(1, 45)),
        )
        if status == "converted":
            lead.converted_customer_id = customers[i % len(customers)].id
        if status == "invalid":
            lead.remark += "（无效原因：号码为空号）"
        db.add(lead)

    # ---- 6. 机会（14）+ 跟进（12） ----
    opportunities: list[CrmOpportunity] = []
    for i in range(14):
        c = customers[i % len(customers)]
        owner = sales_list[i % len(sales_list)]
        roll = i % 7
        status = "lost" if roll == 6 else ("won" if roll in (4, 5) else "open")
        stage = ["initial_visit", "proposal", "quote", "negotiation"][i % 4] if status == "open" else "negotiation"
        amount = [12800, 23800, 39800, 50000, 16800, 29600][i % 6]
        o = CrmOpportunity(
            name=f"{c.name[:6]}-GEO项目{i + 1}期",
            customer_id=c.id, contact_id=contacts[i % len(contacts)].id,
            stage=stage, status=status, amount=amount,
            win_rate={"initial_visit": 20, "proposal": 40, "quote": 60, "negotiation": 80}.get(stage) if status == "open" else None,
            expected_date=date.today() + timedelta(days=random.randint(-20, 50)) if status == "open" else None,
            next_action="发送报价单" if status == "open" else None,
            lost_reason=LOST_REASONS[i % len(LOST_REASONS)] if status == "lost" else None,
            competitors="竞品A" if status == "lost" else None,
            owner_id=owner.id, created_by=owner.id,
            won_at=datetime.now() - timedelta(days=random.randint(5, 60)) if status == "won" else None,
            created_at=datetime.now() - timedelta(days=random.randint(15, 120)),
        )
        db.add(o)
        opportunities.append(o)
    db.flush()

    # 跟进（12）：含逾期/今日/未来，驱动工作台
    next_offsets = [-3, -1, 0, 1, 2, 5, None, None, None, None, None, None]
    for i in range(12):
        o = opportunities[i % len(opportunities)]
        cust = next(c for c in customers if c.id == o.customer_id)
        offset = next_offsets[i]
        next_at = (
            datetime.combine(date.today() + timedelta(days=offset), datetime.min.time()) + timedelta(hours=10)
            if offset is not None else None
        )
        db.add(CrmActivity(
            subject=["电话沟通", "微信跟进", "上门拜访", "方案讲解"][i % 4],
            method=["phone", "wechat", "visit", "meeting"][i % 4],
            content=FOLLOWUP_TEXTS[i % len(FOLLOWUP_TEXTS)],
            occurred_at=datetime.now() - timedelta(days=random.randint(0, 60), hours=random.randint(0, 8)),
            next_at=next_at,
            customer_id=cust.id, contact_id=contacts[i % len(contacts)].id,
            opportunity_id=o.id, owner_id=o.owner_id,
        ))

    # ---- 7. 订单（8）+ 交付 ----
    won_opps = [o for o in opportunities if o.status == "won"][:8]
    while len(won_opps) < 8:  # won 不足 8 时从 open 补（历史成交）
        o = opportunities[len(won_opps) % len(opportunities)]
        o.status = "won"
        o.won_at = datetime.now() - timedelta(days=10)
        won_opps.append(o)
    orders: list[CrmOrder] = []
    days_pool = [5, 12, 20, 28, 2, 45, 60, 8]  # 含本月成交，仪表盘有数
    for i, o in enumerate(won_opps):
        cust = next(c for c in customers if c.id == o.customer_id)
        prod = products[list(products)[i % 3]]
        days_ago = days_pool[i]
        # R19：订单已无状态机，只区分收没收款；交付是否已完成单独用 delivered 标记
        paid_flag = [True, True, True, True, True, True, False, False][i]
        delivered_flag = [True, False, False, True, False, True, False, False][i]
        order = CrmOrder(
            order_no=next_doc_no(db, "order"),
            opportunity_id=o.id, customer_id=cust.id,
            contact_id=o.contact_id, product_id=prod.id,
            quantity=1 + i % 2,
            amount_before=float(o.amount), amount_after=float(o.amount) * (0.9 if i % 2 else 1.0),
            order_date=date.today() - timedelta(days=days_ago),
            pay_status="paid" if paid_flag else "unpaid",
            paid_at=datetime.now() - timedelta(days=days_ago) if paid_flag else None,
            owner_id=o.owner_id, created_by=o.owner_id,
            created_at=datetime.now() - timedelta(days=days_ago),
        )
        db.add(order)
        orders.append(order)
        db.flush()

        if paid_flag:
            db.add(CrmDelivery(
                delivery_no=next_doc_no(db, "delivery"),
                order_id=order.id, customer_id=cust.id, contact_id=o.contact_id,
                product_id=prod.id, quantity=order.quantity,
                deliver_date=order.order_date + timedelta(days=7),
                status="delivered" if delivered_flag else "delivering",
                category=auto_category(db, cust.id),
                is_auto=True, owner_id=o.owner_id,
                remark="由自动交单规则生成",
            ))
    db.commit()
    return {
        "products": len(PRODUCTS), "customers": len(customers), "contacts": len(contacts),
        "leads": len(LEAD_NAMES), "opportunities": len(opportunities),
        "activities": 12, "orders": len(orders),
    }


if __name__ == "__main__":
    from app.db.session import SessionLocal

    db = SessionLocal()
    try:
        stats = run_demo(db)
        total = sum(v for k, v in stats.items() if k != "products")
        print("DEMO DATA SEEDED:", stats)
        print(f"business rows (excl. products): {total}")
        print("账号：admin / Admin!2026Crm（管理员）")
        print(f"     zhangwei / lina / wangfang / chenjie / {DEMO_PASSWORD}（团队）")
    finally:
        db.close()
