# -*- coding: utf-8 -*-
"""R11 仿真数据：对标 Base 真实业务，覆盖全部新功能。一次性脚本。"""
from datetime import date, datetime, timedelta

from app.db.session import SessionLocal
from app.models.customer import CrmCustomer, CrmContact
from app.models.opportunity import CrmOpportunity, CrmActivity
from app.models.order import CrmOrder, CrmOrderProduct, CrmDelivery
from app.models.product import CrmProduct
from app.models.template import CrmActionTemplate, CrmDocNumberRule
from app.models.sys import SysDictOption
from app.models.automation import CrmNotification

db = SessionLocal()
ZW, LN, WF = 25, 26, 27  # 张伟(sales) 李娜(sales) 王芳(ops)


def dv(dtype, label):
    return db.query(SysDictOption).filter_by(dict_type=dtype, label=label).first().value


# ---------- 产品 ----------
PRODS = [
    ("CP001", "AI 获客白银版", 12800, 2560, "standard"),
    ("CP002", "AI 获客黄金版", 23800, 4760, "standard"),
    ("CP003", "AI 获客白金版", 36800, 7360, "standard"),
    ("CP004", "AI 获客钻石版", 48800, 9760, "standard"),
    ("CP005", "出海 GEO 推广", 12800, 2560, "service"),
    ("CP006", "AI 品牌诊断", 1800, 360, "service"),
    ("CP007", "AI 官网宣发版", 3000, 600, "service"),
    ("CP008", "AI 全案定制", 50000, 20000, "custom"),
]
P = {}
for code, name, sale, cost, ptype in PRODS:
    p = CrmProduct(name=name, code=code, ptype=ptype, status="on_sale",
                   sale_price=sale, cost_price=cost, stock=1000,
                   description=name + "（对标 Base 产品库）")
    db.add(p)
    db.flush()
    P[code] = p

# ---------- 客户 ----------
CUSTS = [
    ("拙见科技有限公司", "A", ZW, "电话开发", "政事企服", "AI 营销与获客服务", "中小企业主",
     "西安市雁塔区锦业路 1 号都市之门 A 座", "https://zhuojian.example.com", ["1.1行业头部", "2.1高速扩展", "5.1口碑良好"], "029-88886666"),
    ("陕西若拙智能科技有限公司", "A", ZW, "线上引流", "工业制造", "智能制造解决方案", "制造业企业",
     "西安市高新区科技五路 3 号", "https://ruozhuo.example.com", ["1.2细分冠军", "2.2稳定成熟", "3.1优势显著", "6.1决策轻快"], "029-88997733"),
    ("西安秦岭精密制造有限公司", "B", LN, "客户介绍", "工业制造", "精密零部件加工", "装备制造企业",
     "西安市长安区航天大道 9 号", "https://qinling-mfg.example.com", ["1.3专精特新", "2.2稳定成熟", "4.1轻资产类"], "029-85663322"),
    ("西安博瑞电子科技有限公司", "B", LN, "社交活动", "工业制造", "消费电子代工", "品牌电商",
     "西安市未央区凤城八路 118 号", "https://borui-eco.example.com", ["1.3专精特新", "2.1高速扩展"], "029-86221100"),
    ("陕西民生药业连锁有限公司", "C", LN, "渠道", "健康医疗", "医药零售连锁", "社区居民",
     "西安市碑林区长安北路 14 号", "", ["1.4小微玩家", "2.3收缩维稳", "7.1招标采购"], "029-85337755"),
    ("甘肃星辰文教传媒有限公司", "C", ZW, "展会", "教育", "少儿素质教育", "6-15 岁家庭",
     "兰州市城关区庆阳路 128 号", "https://xingchen-edu.example.com", ["1.4小微玩家", "5.2褒贬不一"], "0931-8855660"),
]
C = {}
for i, (name, grade, owner, src, ind, main, group, addr, web, tags, phone) in enumerate(CUSTS):
    cu = CrmCustomer(
        name=name, grade=grade, owner_id=owner, created_by=owner,
        source=dv("customer_source", src), industry=dv("industry", ind),
        main_business=main, target_group=group, address=addr, website=web or None,
        profile_tags=[dv("customer_profile", t) for t in tags],
        phone=phone, status="active",
        created_at=datetime(2026, 9, 1) + timedelta(days=i * 3),
        updated_at=datetime(2026, 10, 8, 10, 0),
    )
    db.add(cu)
    db.flush()
    C[name[:4]] = cu

# ---------- 联系人（含多归属）----------
CONTACTS = [
    ("拙见科技", "王一博", "决策人", "总经办", "13911001001", ["1.1务实落地型", "10.3专业成就型"], True, []),
    ("拙见科技", "刘敏", "影响者", "品宣/企划部", "13911001002", ["5.1强势主导型", "7.1学习意愿强"], False, []),
    ("陕西若拙", "赵工", "经办人", "信息/运维部", "13922002001", ["1.1务实落地型", "8.1高效干练型"], True, []),
    ("西安秦岭", "李多头", "经办人", "行政/人事部", "13933003001", ["2.2灵活变通型", "9.2长期合作型"], True, ["西安博瑞"]),
    ("西安博瑞", "周海涛", "决策人", "总经办", "13944004001", ["1.2理想主义型", "6.1理性思辨型"], True, []),
    ("陕西民生", "吴芳", "经办人", "市场/营销部", "13955005001", ["8.1高效干练型"], False, []),
    ("甘肃星辰", "马校长", "决策人", "办公室", "13966006001", ["1.1务实落地型", "4.2谨慎内敛型"], True, []),
]
CT = {}
for ckey, name, role, dept, phone, tags, primary, extras in CONTACTS:
    ct = CrmContact(
        customer_id=C[ckey].id, name=name, phone=phone,
        title={"决策人": "总经理", "影响者": "市场总监", "经办人": "部门经理"}[role] if name not in ("王一博", "马校长") else ("董事长" if name == "王一博" else "校长"),
        role=dv("contact_role", role), dept=dv("contact_dept", dept),
        profile_tags=[dv("contact_profile", t) for t in tags],
        is_primary=primary,
        extra_customer_ids=[C[e].id for e in extras] or None,
        created_at=datetime(2026, 9, 2, 14, 30),
    )
    db.add(ct)
    db.flush()
    CT[name] = ct

# ---------- 商机 ----------
OPPS = [
    ("拙见科技·黄金版获客", "拙见科技", ZW, "谈判", "won", 15800, 66, ["CP002"], date(2026, 9, 20), True, None),
    ("若拙智能·钻石版+出海GEO", "陕西若拙", ZW, "谈判", "open", 61600, 71, ["CP004", "CP005"], date(2026, 10, 25), False, None),
    ("秦岭精密·白银版", "西安秦岭", LN, "方案", "open", 12800, 69, ["CP001"], date(2026, 10, 30), False, None),
    ("博瑞电子·白金版", "西安博瑞", LN, "报价", "lost", 36800, 40, ["CP003"], date(2026, 9, 15), False, "预算削减，竞争对手低价切入"),
]
O = {}
MAIN_CT = {"拙见科技": "王一博", "陕西若拙": "赵工", "西安秦岭": "李多头", "西安博瑞": "周海涛"}
for name, cust, owner, stage, status, amount, win, prods, expected, won, lost in OPPS:
    op = CrmOpportunity(
        name=name, customer_id=C[cust].id, contact_id=CT[MAIN_CT[cust]].id,
        stage=dv("opp_stage", stage), status=status, amount=amount, win_rate=win,
        expected_date=expected, owner_id=owner, created_by=owner,
        product_ids=[P[c].id for c in prods],
        won_at=datetime(2026, 9, 22, 16, 0) if won else None,
        lost_reason=lost, created_at=datetime(2026, 9, 5, 9, 0),
        next_action="推进合同签署" if status == "open" else None,
    )
    db.add(op)
    db.flush()
    O[name[:5]] = op

# ---------- 跟进 ----------
ACTS = [
    ("拙见科技", ZW, "电话", 25, "首次电话沟通，介绍 AI 获客方案价值，对方兴趣浓厚",
     ["发展趋势", "产品性能", "利益买点", "独特价值", "操作流程", "询问价格", "经营状况", "同业刺激",
      "分析行业", "共同话题", "接触同行", "明确角色", "投入历史"],
     ["A"] * 6, ["王一博"], "对方兴趣高，约线下深谈并准备方案"),
    ("拙见科技", ZW, "上门", 18, "上门演示黄金版，现场输出设计方案并谈定价格区间",
     ["发出邀约", "设计方案", "商务谈判"], ["A", "A", "B", "A", "B", "A"], ["王一博", "刘敏"], "推进合同签署"),
    ("拙见科技", ZW, "微信", 8, "确认合同条款与付款安排，完成签约收款",
     ["签约收款"], ["A", "B", "A", "A", "A", "A"], ["刘敏"], None),
    ("陕西若拙", ZW, "会面", 6, "与信息部对齐出海 GEO 推广方案，技术细节确认",
     ["分析行业", "设计方案"], ["B", "B", "B", "A", "B", "A"], ["赵工"], "补充竞品对比材料后再约决策人"),
    ("西安秦岭", LN, "电话", 4, "初步接触，了解精密加工行业获客痛点",
     ["发展趋势", "产品性能"], None, ["李多头"], "下次带同行业案例集"),
    ("西安博瑞", LN, "上门", 20, "报价后对方反馈预算不足，本轮丢单复盘",
     ["询问价格", "设计方案", "商务谈判"], ["C", "B", "B", "B", "C", "B"], ["周海涛"], "季度后回访"),
]
OPP_BY_CUST = {"拙见科技": "拙见科技·", "陕西若拙": "若拙智能·", "西安秦岭": "秦岭精密·", "西安博瑞": "博瑞电子·"}
for cust, owner, method, days_ago, content, checklist, ratings, contacts, strategy in ACTS:
    codes = [dv("comm_checklist", c) for c in checklist]
    quality = None
    if ratings:
        cc = ratings.count("C")
        ca = ratings.count("A")
        cb = ratings.count("B")
        quality = "C" if cc >= 3 else ("A" if ca >= 4 else ("B" if cb >= 4 else "C"))
    progress = len(codes)
    gate = ("i15" in codes) or (quality == "A") or (progress > 12)
    db.add(CrmActivity(
        customer_id=C[cust].id, method=dv("touch_method", method), content=content,
        checklist=codes,
        rating_urgency=ratings[0] if ratings else None,
        rating_funding=ratings[1] if ratings else None,
        rating_decision=ratings[2] if ratings else None,
        rating_company=ratings[3] if ratings else None,
        rating_product=ratings[4] if ratings else None,
        rating_personal=ratings[5] if ratings else None,
        progress=progress, quality=quality, gate_hit=gate,
        strategy=strategy,
        contact_ids=[CT[n].id for n in contacts], contact_id=CT[contacts[0]].id,
        opportunity_id=O[OPP_BY_CUST[cust]].id,
        owner_id=owner,
        occurred_at=datetime(2026, 10, 10, 10, 0) - timedelta(days=days_ago),
        next_at=datetime(2026, 10, 14, 23, 59) if cust == "陕西若拙" else None,
    ))

# ---------- 订单 ----------
def mk_order(no, cust, opp_key, owner, prods_qty, amount, received, status, d, paid_date=None):
    main = prods_qty[0]
    o = CrmOrder(
        order_no=no, customer_id=C[cust].id, opportunity_id=O[opp_key].id if opp_key else None,
        contact_id=CT[{"拙见科技": "刘敏", "陕西若拙": "赵工", "陕西民生": "吴芳"}[cust]].id,
        product_id=P[main[0]].id, quantity=main[1],
        amount_before=amount, amount_after=amount, contract_amount=amount, received_amount=received,
        order_date=d,
        pay_status="paid" if paid_date else "unpaid",
        paid_at=datetime(paid_date.year, paid_date.month, paid_date.day, 15, 0) if paid_date else None,
        owner_id=owner, created_by=owner, created_at=datetime(d.year, d.month, d.day, 10, 0),
        remark="仿真数据（对标 Base 三口径）",
    )
    db.add(o)
    db.flush()
    for code, qty in prods_qty:
        db.add(CrmOrderProduct(order_id=o.id, product_id=P[code].id, quantity=qty, price=float(P[code].sale_price)))
    return o


o1 = mk_order("HTBZ20260922-001", "拙见科技", "拙见科技·", ZW, [("CP002", 1)], 15800, 15800, "paid", date(2026, 9, 22), date(2026, 9, 23))
o1.status = "completed"
o2 = mk_order("HTBZ20261009-001", "拙见科技", None, ZW, [("CP002", 1), ("CP005", 1)], 36600, 3000, "paid", date(2026, 10, 9), date(2026, 10, 10))
o3 = mk_order("HTBZ20261010-001", "陕西若拙", "若拙智能·", ZW, [("CP004", 1), ("CP005", 1)], 61600, 20000, "pending_pay", date(2026, 10, 10))
o4 = mk_order("HTBZ20260928-001", "陕西民生", None, LN, [("CP001", 1)], 12800, 0, "draft", date(2026, 9, 28))

# ---------- 交付 ----------
DELS = [
    ("JF20260923-001", o1, "拙见科技", "after_sales", "delivered", "pioneer", date(2026, 9, 24), date(2026, 9, 30)),
    ("JF20261010-001", o2, "拙见科技", "executing", "delivering", "repurchase", date(2026, 10, 10), date(2026, 10, 16)),
    ("JF20261010-002", o3, "陕西若拙", "waiting", "pending", "pioneer", None, date(2026, 10, 20)),
]
for no, o, cust, stage, status, cat, accepted, deliver in DELS:
    db.add(CrmDelivery(
        delivery_no=no, order_id=o.id, customer_id=C[cust].id,
        product_id=o.product_id, quantity=o.quantity,
        deliver_date=deliver, status=status, stage=stage,
        submitter_id=o.created_by, submit_at=o.created_at,
        accepted_at=datetime(accepted.year, accepted.month, accepted.day, 9, 30) if accepted else None,
        category=cat, is_auto=True, owner_id=WF,
        remark="自动交单生成（仿真）",
    ))

# ---------- 动作模板 ----------
for name, atype, content, channels in [
    ("开荒首日电话", "电话", "您好，我是您的专属交付顾问，今天正式接手服务开通……（开荒 SOP 首日话术）", ["phone"]),
    ("复购季回访", "拜访", "服务满 90 天回访：使用数据回顾 + 新功能推荐 + 续费优惠……", ["phone", "wechat"]),
    ("续费提醒", "其他", "合同到期前 30 天提醒：发送使用报告与续费方案……", ["wechat"]),
]:
    db.add(CrmActionTemplate(name=name, atype=dv("action_type", atype),
                             content_template=content, channels=channels, owner_id=WF))

# ---------- 通知 ----------
db.add(CrmNotification(user_id=ZW, ntype="automation",
                       title="单子来啦：跟单达标（进度 13/20，质量 A 级），建议转商机",
                       link="/customers", created_at=datetime(2026, 9, 15, 11, 0)))
db.add(CrmNotification(user_id=ZW, ntype="automation",
                       title="订单 HTBZ20260922-001 已支付，交付单已自动生成",
                       link="/deliveries", created_at=datetime(2026, 9, 23, 15, 0)))
db.add(CrmNotification(user_id=LN, ntype="automation",
                       title="单子来啦：跟单达标（勾到设计方案），建议转商机",
                       link="/customers", created_at=datetime(2026, 10, 4, 16, 0)))

db.commit()
db.query(CrmDocNumberRule).filter_by(doc_type="order").update({"current_seq": 1, "current_period": "202610"})
# R11 修复：交付规则同步推进，否则后续支付取号 JF20261010-001 撞种子数据唯一索引（自动交单 1062）
db.query(CrmDocNumberRule).filter_by(doc_type="delivery").update({"current_seq": 2, "current_period": "202610"})
db.commit()

print("仿真数据完成：客户", db.query(CrmCustomer).count(),
      "联系人", db.query(CrmContact).count(),
      "产品", db.query(CrmProduct).count(),
      "商机", db.query(CrmOpportunity).count(),
      "跟进", db.query(CrmActivity).count(),
      "订单", db.query(CrmOrder).count(),
      "明细", db.query(CrmOrderProduct).count(),
      "交付", db.query(CrmDelivery).count())
