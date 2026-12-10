# -*- coding: utf-8 -*-
"""批量仿真数据：客户/联系人/线索/商机/订单/交付/跟进/通知/审计，覆盖全部状态。

在应用环境内执行（DB 由 DATABASE_URL 决定）：
    python seed_sim_bulk.py            # 库里有业务数据则拒绝执行
    python seed_sim_bulk.py --force    # 先清空业务表再灌
"""
from __future__ import annotations

import random
import sys
from datetime import date, datetime, time, timedelta

from app.db.session import SessionLocal
from app.models.automation import CrmNotification
from app.models.customer import CrmContact, CrmCustomer
from app.models.lead import CrmLead
from app.models.opportunity import CrmActivity, CrmOpportunity
from app.models.order import CrmDelivery, CrmOrder, CrmOrderProduct
from app.models.product import CrmProduct
from app.models.sys import SysAuditLog, SysDictOption, SysUser
from app.models.template import CrmDocNumberRule
from app.services.numbering import _period_of

RNG = random.Random(20261019)
TODAY = date.today()
NOW = datetime.now()

db = SessionLocal()

# ---------- 基础数据 ----------


def dict_values(dtype: str) -> list[str]:
    rows = db.query(SysDictOption.value).filter(SysDictOption.dict_type == dtype).all()
    return [r[0] for r in rows]


def dict_label(dtype: str, value: str) -> str:
    row = db.query(SysDictOption).filter_by(dict_type=dtype, value=value).first()
    return row.label if row else value


USERS = {u.username: u for u in db.query(SysUser).all()}
SALES = [USERS[k] for k in ("zhangwei", "lina") if k in USERS]
MANAGER = USERS.get("chenjie") or (SALES[0] if SALES else None)
OPS = USERS.get("wangfang") or (SALES[0] if SALES else None)
ADMIN = USERS.get("admin") or (SALES[0] if SALES else None)
OWNER_POOL = (SALES + ([MANAGER] if MANAGER else [])) or ([ADMIN] if ADMIN else [])

SRC_CUST = dict_values("customer_source")
INDUSTRY = dict_values("industry")
PROFILE_C = dict_values("customer_profile")
ROLE_C = dict_values("contact_role")
DEPT_C = dict_values("contact_dept")
PROFILE_T = dict_values("contact_profile")
STAGE = dict_values("opp_stage")
METHOD = dict_values("touch_method")
CHECK = dict_values("comm_checklist")
SOURCE_LEAD = dict_values("lead_source")
D_STAGE = dict_values("delivery_stage")

# ---------- 幂等保护 ----------

existing = (db.query(CrmCustomer).count() + db.query(CrmLead).count()
            + db.query(CrmOrder).count() + db.query(CrmProduct).count())
if existing and "--force" not in sys.argv:
    print(f"库里已有业务数据（{existing} 条），如需重灌请加 --force")
    raise SystemExit(1)

if existing:
    for model in (
        CrmActivity, CrmDelivery, CrmOrderProduct, CrmOrder, CrmOpportunity,
        CrmLead, CrmContact, CrmCustomer, CrmProduct, CrmNotification, SysAuditLog,
    ):
        db.query(model).delete()
    db.query(CrmDocNumberRule).update({CrmDocNumberRule.current_seq: 0, CrmDocNumberRule.current_period: ""})
    db.commit()
    print("已清空旧业务数据")

# ---------- 产品 24 个（含下架） ----------

PRODUCT_SEED = [
    ("AI 获客白银版", "standard", 12800), ("AI 获客黄金版", "standard", 23800),
    ("AI 获客白金版", "standard", 36800), ("AI 获客钻石版", "standard", 48800),
    ("出海 GEO 推广", "service", 12800), ("AI 品牌诊断", "service", 1800),
    ("AI 官网宣发版", "service", 3000), ("AI 全案定制", "custom", 50000),
    ("AI 舆情监测", "service", 18800), ("AI 知识图谱", "custom", 39800),
    ("AI 内容中台", "standard", 28800), ("AI 私域运营", "service", 9800),
    ("GEO 关键词包", "service", 6800), ("AI 短视频代运营", "service", 15000),
    ("AI 名片系统", "standard", 3600), ("AI 客服机器人", "standard", 19800),
    ("AI 选品分析", "service", 8800), ("AI 数据看板", "custom", 32000),
    ("AI 品牌全案（年度）", "custom", 120000), ("AI 出海合规包", "service", 26000),
    ("AI 招商加盟版", "standard", 42000), ("AI 招聘助手", "service", 12000),
    ("AI 知识产权监测", "service", 7600), ("AI 渠道分销系统", "custom", 56000),
]
products: list[CrmProduct] = []
for i, (name, ptype, price) in enumerate(PRODUCT_SEED, start=1):
    status = "off_sale" if i in (7, 16, 23) else "on_sale"
    p = CrmProduct(
        name=name, code=f"CP{i:03d}", ptype=ptype, status=status,
        sale_price=price, cost_price=round(price * 0.2, 2), stock=RNG.choice([0, 50, 120, 300, 800, 1500]),
        description=f"{name}，仿真数据",
    )
    db.add(p)
    products.append(p)
db.flush()

# ---------- 客户 60 个（ABCD 全等级，active/lost/frozen） ----------

CITIES = ["西安", "咸阳", "宝鸡", "榆林", "渭南", "汉中", "延安", "铜川", "安康", "商洛"]
BRANDS = ["拙见", "若拙", "智汇", "康泰", "秦岭", "钛谷", "博瑞", "天穹", "云图", "星海",
          "蓝湾", "启元", "恒信", "中科", "弘毅", "远望", "金石", "鼎盛", "嘉禾", "维正"]
SUFFIX = ["科技有限公司", "智能装备有限公司", "信息技术有限公司", "新材料有限公司",
          "精密制造有限公司", "医疗器械有限公司", "环保科技有限公司", "供应链管理有限公司"]

customers: list[CrmCustomer] = []
DISTRICTS = ["高新", "经开", "曲江", "雁塔", "未央", "碑林", "莲湖", "灞桥"]
seen_names: set[str] = set()
for i in range(60):
    base = f"{CITIES[i % len(CITIES)]}{BRANDS[i % len(BRANDS)]}{SUFFIX[i % len(SUFFIX)]}"
    name = base
    k = 0
    while name in seen_names:  # 保证客户名唯一，避免查重弹窗干扰演示
        name = base.replace("有限公司", f"{DISTRICTS[k % len(DISTRICTS)]}分公司")
        k += 1
    seen_names.add(name)
    grade = ["A", "B", "C", "D"][i % 4]
    status = "active" if i % 10 not in (6, 9) else ("lost" if i % 10 == 6 else "frozen")
    owner = OWNER_POOL[i % len(OWNER_POOL)]
    created = NOW - timedelta(days=RNG.randint(20, 300), hours=RNG.randint(0, 20))
    c = CrmCustomer(
        name=name, source=SRC_CUST[i % len(SRC_CUST)], industry=INDUSTRY[i % len(INDUSTRY)],
        grade=grade, status=status, customer_type="company",
        area=float(RNG.choice([200, 500, 1200, 3000, 8000, 20000])),
        employee_count=RNG.choice([12, 35, 80, 150, 320, 800, 2000]),
        phone=f"029-8{RNG.randint(100000, 999999)}",
        address=f"{CITIES[i % len(CITIES)]}市高新区科技路 {RNG.randint(1, 200)} 号",
        website=f"https://crm-demo-{i + 1}.example.com",
        profile_tags=RNG.sample(PROFILE_C, 3),
        main_business=f"{dict_label('industry', INDUSTRY[i % len(INDUSTRY)])}相关产品与服务的研发、销售",
        target_group=RNG.choice(["中小企业主", "制造业企业", "政府事业单位", "品牌电商", "医院与诊所"]),
        is_oem=(i % 17 == 0),
        remark="仿真数据，可用于演示" if i % 5 == 0 else None,
        owner_id=owner.id, created_by=owner.id, updated_by=owner.id,
        created_at=created, updated_at=created + timedelta(days=RNG.randint(0, 10)),
    )
    db.add(c)
    customers.append(c)
db.flush()

# ---------- 联系人 96 个（角色/部门全覆盖，主联系人唯一） ----------

SURNAME = "王李张刘陈杨赵黄周吴徐孙马胡郭何高林罗郑梁"
GIVEN = ["伟", "芳", "娜", "强", "敏", "静", "磊", "洋", "艳", "军", "涛", "丽", "鹏", "霞", "刚", "婷"]
TITLES = ["董事长/总经理", "副总/总监", "经理/主任", "主管", "工程师", "采购专员"]

contacts: list[CrmContact] = []
for idx, c in enumerate(customers):
    count = 2 if idx % 2 == 0 else 1
    for j in range(count):
        name = RNG.choice(SURNAME) + RNG.choice(GIVEN) + (RNG.choice(["", "先生", "女士"]))
        ct = CrmContact(
            customer_id=c.id, name=name,
            phone=f"1{RNG.choice('3578')}{RNG.randint(100000000, 999999999)}",
            wechat=f"wx_{idx}_{j}",
            title=TITLES[(idx + j) % len(TITLES)],
            role=ROLE_C[(idx + j) % len(ROLE_C)],
            dept=DEPT_C[(idx * 2 + j) % len(DEPT_C)],
            gender=RNG.choice(["M", "F"]),
            birthday=date(1975 + RNG.randint(0, 25), RNG.randint(1, 12), RNG.randint(1, 28)),
            is_primary=(j == 0),
            profile_tags=RNG.sample(PROFILE_T, 2),
            remark="关键决策人" if j == 0 and idx % 7 == 0 else None,
            created_by=c.owner_id,
        )
        db.add(ct)
        contacts.append(ct)
db.flush()

by_customer: dict[int, list[CrmContact]] = {}
for ct in contacts:
    by_customer.setdefault(ct.customer_id, []).append(ct)

# ---------- 线索 60 个（new/working/converted/invalid 全覆盖） ----------

LEAD_STATUS = ["new", "working", "converted", "invalid"]
leads: list[CrmLead] = []
for i in range(60):
    status = LEAD_STATUS[i % 4]
    owner = SALES[i % len(SALES)] if SALES else ADMIN
    created = NOW - timedelta(days=RNG.randint(0, 25), hours=RNG.randint(0, 23))
    if status == "new" and i % 8 == 0:
        created = NOW - timedelta(days=RNG.randint(9, 20))  # 超 7 天未跟进，触发回收
    conv_c = customers[i % len(customers)] if status == "converted" else None
    lead = CrmLead(
        name=f"{CITIES[i % len(CITIES)]}{BRANDS[(i + 3) % len(BRANDS)]}（线索 {i + 1:02d}）",
        source=SOURCE_LEAD[i % len(SOURCE_LEAD)], status=status,
        phone=f"1{RNG.choice('3578')}{RNG.randint(100000000, 999999999)}",
        customer_type="company", main_business="企业服务", website=f"https://lead-{i + 1}.example.com",
        address=f"{CITIES[i % len(CITIES)]}市经开区凤城路 {RNG.randint(1, 99)} 号",
        remark="展会上扫码获取" if i % 6 == 0 else None,
        converted_customer_id=conv_c.id if conv_c else None,
        converted_contact_id=(by_customer[conv_c.id][0].id if conv_c and by_customer.get(conv_c.id) else None),
        owner_id=owner.id, created_by=owner.id,
        created_at=created, updated_at=created + timedelta(days=RNG.randint(0, 3)),
    )
    db.add(lead)
    leads.append(lead)
db.flush()

# ---------- 商机 72 个（4 阶段 × open/won/lost） ----------

OPP_NAME = ["AI 获客系统年度采购", "GEO 出海推广项目", "品牌官网改版", "AI 客服机器人试点",
            "私域运营代运营", "数据看板定制开发", "舆情监测年费", "招商加盟数字化",
            "知识图谱建设", "短视频代运营"]
opps: list[CrmOpportunity] = []
for i in range(72):
    cust = customers[i % len(customers)]
    cts = by_customer.get(cust.id, [])
    status = ["open", "open", "won", "lost"][i % 4]
    stage = RNG.choice(STAGE)  # 与状态解耦，保证 4 个阶段都有开放商机
    amount = float(RNG.choice([9800, 12800, 23800, 36800, 48800, 66000, 120000, 260000]))
    expected = TODAY + timedelta(days=RNG.randint(-45, 90))
    created = NOW - timedelta(days=RNG.randint(5, 180))
    won = status == "won"
    won_dt = (NOW - timedelta(days=RNG.randint(1, 28)) if i % 3 == 0
              else NOW - timedelta(days=RNG.randint(30, 120)))
    o = CrmOpportunity(
        name=f"{cust.name[:6]}·{OPP_NAME[i % len(OPP_NAME)]}",
        customer_id=cust.id, contact_id=(cts[0].id if cts else None),
        stage=stage, status=status, amount=amount,
        win_rate=RNG.choice([10, 25, 40, 55, 70, 85, 95]),
        expected_date=expected,
        next_action=RNG.choice(["约客户看方案", "确认预算", "安排产品演示", "等待招标结果", "推进合同评审", None]),
        lost_reason=(RNG.choice(["价格超预算", "选择了竞品", "项目暂停", "决策链变更"]) if status == "lost" else None),
        competitors=(RNG.choice(["竞品 A", "竞品 B", "无"]) if i % 5 == 0 else None),
        product_ids=[products[i % len(products)].id],
        priority=RNG.choice(["high", "medium", "low"]),
        remark="仿真商机",
        won_at=(won_dt if won else None),
        actual_amount=(round(amount * RNG.uniform(0.8, 1.0), 2) if won else None),
        actual_date=(won_dt.date() if won else None),
        owner_id=cust.owner_id, created_by=cust.owner_id,
        created_at=created, updated_at=created + timedelta(days=RNG.randint(0, 20)),
    )
    db.add(o)
    opps.append(o)
db.flush()

# 让看板「赢单率」有样本：该指标按当日 win_at / updated_at 统计，需有今日赢单与今日关闭
_today = datetime.combine(TODAY, time(9, 30))
for _o in [x for x in opps if x.status == "won"][:2]:
    _o.won_at = _today
    _o.updated_at = _today
for _o in [x for x in opps if x.status == "lost"][:2]:
    _o.updated_at = datetime.combine(TODAY, time(15, 0))

# 本月新增客户（仪表盘「本月新增」口径），其余保持历史分布
for _c in customers[:8]:
    _c.created_at = NOW - timedelta(days=RNG.randint(0, 18), hours=RNG.randint(0, 10))

opps_by_customer: dict[int, list[CrmOpportunity]] = {}
for o in opps:
    opps_by_customer.setdefault(o.customer_id, []).append(o)

# ---------- 订单 48 个（draft/pending_pay/paid/completed/cancelled） ----------

PAID_FLAGS = [True, True, False, True, False, True]  # R19：只看收没收钱
rules = {r.doc_type: r for r in db.query(CrmDocNumberRule).all()}
seq_map: dict[tuple[str, str], int] = {}


def next_no(doc_type: str, d: date) -> str:
    rule = rules.get(doc_type)
    prefix = rule.prefix if rule else ("HTBZ" if doc_type == "order" else "JF")
    fmt = rule.date_format if rule else "%Y%m%d"
    reset = rule.reset_rule if rule else "month"
    period = _period_of(d, reset)
    key = (doc_type, period)
    seq_map[key] = seq_map.get(key, 0) + 1
    return f"{prefix}{d.strftime(fmt)}-{seq_map[key]:03d}"


orders: list[CrmOrder] = []
for i in range(48):
    cust = customers[(i * 3) % len(customers)]
    cts = by_customer.get(cust.id, [])
    own_opps = [x for x in opps_by_customer.get(cust.id, []) if x.status == "won"] or opps_by_customer.get(cust.id) or opps
    opp = own_opps[i % len(own_opps)]
    paid_flag = PAID_FLAGS[i % len(PAID_FLAGS)]
    order_date = TODAY - timedelta(days=RNG.randint(0, 55))
    prod = products[i % len(products)]
    qty = RNG.randint(1, 3)
    amount = prod.sale_price * qty
    pay_status = "paid" if paid_flag else "unpaid"
    paid_at = (datetime.combine(order_date, time(10, 30)) + timedelta(days=RNG.randint(0, 3))
               if pay_status == "paid" else None)
    o = CrmOrder(
        order_no=next_no("order", order_date), opportunity_id=opp.id,
        customer_id=cust.id, contact_id=(cts[0].id if cts else None),
        product_id=prod.id, quantity=qty,
        amount_before=amount, amount_after=amount, order_date=order_date,
        pay_status=pay_status, paid_at=paid_at,
        contract_amount=amount,
        received_amount=(round(amount * 0.5, 2) if pay_status == "paid" else 0),
        owner_id=cust.owner_id, created_by=cust.owner_id,
        remark="仿真订单，未上传合同" if i % 4 else None,
        won_at=(datetime.combine(order_date, time(9, 0))),
        created_at=datetime.combine(order_date, time(9, 0)),
    )
    db.add(o)
    orders.append(o)
db.flush()

# 订单产品明细（多产品订单）
for i, o in enumerate(orders):
    if i % 3:
        continue
    second = products[(i + 5) % len(products)]
    db.add(CrmOrderProduct(order_id=o.id, product_id=o.product_id, quantity=o.quantity, price=o.amount_after / max(o.quantity, 1)))
    db.add(CrmOrderProduct(order_id=o.id, product_id=second.id, quantity=1, price=second.sale_price))
db.flush()

# ---------- 交付 36 个（pending/delivering/delivered/cancelled × 10 段阶段） ----------

deliveries: list[CrmDelivery] = []
paid_orders = [o for o in orders if o.status in ("paid", "completed", "pending_pay")]
for i in range(36):
    o = paid_orders[i % len(paid_orders)]
    status = ["pending", "delivering", "delivered", "cancelled"][i % 4]
    if status == "pending":
        deliver_date = TODAY + timedelta(days=RNG.randint(1, 15))
    elif status == "delivering":
        deliver_date = TODAY + timedelta(days=RNG.randint(-2, 3))
    elif status == "delivered":
        deliver_date = TODAY - timedelta(days=RNG.randint(1, 40))
    else:
        deliver_date = TODAY + timedelta(days=RNG.randint(-10, 10))
    stage = D_STAGE[i % len(D_STAGE)]
    d = CrmDelivery(
        delivery_no=next_no("delivery", TODAY - timedelta(days=RNG.randint(0, 40))),
        order_id=o.id, customer_id=o.customer_id, contact_id=o.contact_id,
        product_id=o.product_id, quantity=o.quantity,
        deliver_date=deliver_date, status=status, stage=stage,
        submitter_id=o.created_by, submit_at=o.created_at,
        accepted_at=(o.created_at + timedelta(days=1) if status in ("delivering", "delivered") else None),
        category=("pioneer" if i % 3 else "repurchase"),
        is_auto=False, owner_id=(OPS.id if OPS else o.owner_id),
        remark="仿真交付",
    )
    db.add(d)
    deliveries.append(d)
db.flush()

# ---------- 跟进 132 条（逾期/今日/本周/无下次，评级与清单全覆盖） ----------

CONTENT = [
    "电话沟通了今年的推广预算，客户表示 Q4 有追加计划",
    "上门演示了获客系统，客户对线索自动分配功能很感兴趣",
    "微信同步了报价单，等待客户内部评审",
    "参加客户举办的行业沙龙，交换了决策人名片",
    "邮件发送了方案初稿，客户反馈需要补充竞品对比",
    "现场勘察了客户门店，确认了物料摆放位置",
    "与客户技术负责人确认了接口对接方案",
    "客户来访公司，参观了交付团队并了解了服务流程",
]
NEXT_STEP = ["下周再约决策人面谈", "等待客户内部评审结果", "准备合同条款", "安排产品试用", "补充竞品对比材料"]
STRATEGY = ["强调交付周期优势", "用同行业案例建立信任", "先小单试点降低决策风险", "推动技术负责人背书"]

activities: list[CrmActivity] = []
for i in range(132):
    cust = customers[i % len(customers)]
    cts = by_customer.get(cust.id, [])
    own_opps = opps_by_customer.get(cust.id) or []
    opp = (own_opps[i % len(own_opps)] if own_opps and i % 3 == 0 else None)
    checked = RNG.sample(CHECK, RNG.randint(0, 18))
    progress = len(checked)
    quality = ["A", "B", "C"][i % 3] if i % 5 else None
    ratings = {k: RNG.choice(["A", "B", "C"]) for k in (
        "rating_urgency", "rating_funding", "rating_decision",
        "rating_company", "rating_product", "rating_personal")}
    if i % 4 == 0:
        ratings["rating_decision"] = None  # 部分未评，用来验证"未评"展示
    occurred = NOW - timedelta(days=RNG.randint(0, 100), hours=RNG.randint(0, 12))
    bucket = i % 4
    if bucket == 0:
        next_at = occurred + timedelta(days=RNG.randint(1, 6))  # 多为逾期
    elif bucket == 1:
        next_at = datetime.combine(TODAY, time(RNG.randint(9, 19), RNG.choice([0, 30])))
    elif bucket == 2:
        next_at = NOW + timedelta(days=RNG.randint(1, 6), hours=RNG.randint(0, 8))
    else:
        next_at = None
    a = CrmActivity(
        subject=RNG.choice(["首次拜访", "方案沟通", "报价跟进", "需求确认", "商务谈判", "售后回访"]),
        method=METHOD[i % len(METHOD)], content=CONTENT[i % len(CONTENT)],
        checklist=checked,
        **ratings,
        progress=progress, quality=quality,
        gate_hit=(quality == "A" or progress > 12 or "i15" in checked),
        strategy=STRATEGY[i % len(STRATEGY)],
        next_step=NEXT_STEP[i % len(NEXT_STEP)],
        occurred_at=occurred, next_at=next_at,
        customer_id=cust.id, contact_ids=[c.id for c in cts[:2]] or None,
        contact_id=(cts[0].id if cts else None),
        opportunity_id=(opp.id if opp else None),
        owner_id=cust.owner_id, created_at=occurred, updated_at=occurred,
    )
    db.add(a)
    activities.append(a)
db.flush()

# ---------- 通知 32 条（已读/未读 × 4 类） ----------

NTYPES = ["assign", "activity_due", "delivery_due", "automation"]
for i in range(32):
    t = NTYPES[i % len(NTYPES)]
    target = activities[i % len(activities)] if t != "delivery_due" else deliveries[i % len(deliveries)]
    title = {
        "assign": "你有新的线索待跟进",
        "activity_due": "跟进任务今日到期",
        "delivery_due": "交付项目临期提醒",
        "automation": "客户超过 7 天未跟进",
    }[t]
    db.add(CrmNotification(
        user_id=OWNER_POOL[i % len(OWNER_POOL)].id, ntype=t, title=title,
        body=f"关联记录 #{target.id}，请及时处理", link=None, is_read=(i % 3 == 0),
        created_at=NOW - timedelta(hours=RNG.randint(1, 240)),
    ))

# ---------- 审计日志 48 条 ----------

for i in range(48):
    kind = ["create", "update", "state_change", "assign", "delete"][i % 5]
    if i % 2:
        table, rid = "crm_orders", orders[i % len(orders)].id
    else:
        table, rid = "crm_customers", customers[i % len(customers)].id
    db.add(SysAuditLog(
        table_name=table, record_id=rid, action=kind,
        changed={"status": {"old": "draft", "new": "pending_pay"}} if kind == "state_change" else None,
        operator_id=OWNER_POOL[i % len(OWNER_POOL)].id,
        created_at=NOW - timedelta(days=RNG.randint(0, 60), hours=RNG.randint(0, 20)),
    ))

# ---------- 编号计数器对齐（避免后续新建撞号） ----------

for doc_type in ("order", "delivery"):
    rule = rules.get(doc_type)
    if not rule:
        continue
    period = _period_of(TODAY, rule.reset_rule)
    rule.current_period = period
    rule.current_seq = seq_map.get((doc_type, period), 0)

db.commit()

# ---------- 统计 ----------

print("=== 仿真数据写入完成 ===")
for label, model in [
    ("产品", CrmProduct), ("客户", CrmCustomer), ("联系人", CrmContact), ("线索", CrmLead),
    ("商机", CrmOpportunity), ("订单", CrmOrder), ("订单明细", CrmOrderProduct),
    ("交付", CrmDelivery), ("跟进", CrmActivity), ("通知", CrmNotification), ("审计", SysAuditLog),
]:
    print(f"  {label:6s} {db.query(model).count():4d}")
print("  订单状态:", dict(db.query(CrmOrder.status, __import__("sqlalchemy").func.count()).group_by(CrmOrder.status).all()))
print("  商机状态:", dict(db.query(CrmOpportunity.status, __import__("sqlalchemy").func.count()).group_by(CrmOpportunity.status).all()))
print("  交付状态:", dict(db.query(CrmDelivery.status, __import__("sqlalchemy").func.count()).group_by(CrmDelivery.status).all()))
print("  线索状态:", dict(db.query(CrmLead.status, __import__("sqlalchemy").func.count()).group_by(CrmLead.status).all()))
print("  客户等级:", dict(db.query(CrmCustomer.grade, __import__("sqlalchemy").func.count()).group_by(CrmCustomer.grade).all()))
db.close()
