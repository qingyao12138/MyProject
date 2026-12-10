# -*- coding: utf-8 -*-
"""R11 仿真数据 v2（大批量）：客户12/联系人18/产品10/商机8/跟进14/订单8/交付6/线索16/模板4/通知5。
字典 label 均按实际库校准；编号规则同步推进（防撞号）。一次性脚本。"""
from datetime import date, datetime, timedelta

from app.db.session import SessionLocal
from app.models.customer import CrmCustomer, CrmContact
from app.models.lead import CrmLead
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


# ---------- 产品 10 ----------
PRODS = [
    ("CP001", "AI 获客白银版", 12800, 2560, "standard"),
    ("CP002", "AI 获客黄金版", 23800, 4760, "standard"),
    ("CP003", "AI 获客白金版", 36800, 7360, "standard"),
    ("CP004", "AI 获客钻石版", 48800, 9760, "standard"),
    ("CP005", "出海 GEO 推广", 12800, 2560, "service"),
    ("CP006", "AI 品牌诊断", 1800, 360, "service"),
    ("CP007", "AI 官网宣发版", 3000, 600, "service"),
    ("CP008", "AI 全案定制", 50000, 20000, "custom"),
    ("CP009", "AI 舆情监测", 18800, 3760, "service"),
    ("CP010", "AI 知识图谱", 39800, 7960, "custom"),
]
P = {}
for code, name, sale, cost, ptype in PRODS:
    p = CrmProduct(name=name, code=code, ptype=ptype, status="on_sale",
                   sale_price=sale, cost_price=cost, stock=1000, description=name + "（仿真 v2）")
    db.add(p); db.flush(); P[code] = p

# ---------- 客户 12 ----------
CUSTS = [
    ("拙见科技有限公司", "A", ZW, "电话开发", "政事企服", "AI 营销与获客服务", "中小企业主",
     "西安市雁塔区锦业路 1 号都市之门 A 座", "https://zhuojian.example.com", ["1.1行业头部", "2.1高速扩展", "5.1口碑良好"], "029-88886666"),
    ("陕西若拙智能科技有限公司", "A", ZW, "线上引流", "工业制造", "智能制造解决方案", "制造业企业",
     "西安市高新区科技五路 3 号", "https://ruozhuo.example.com", ["1.2细分冠军", "2.2稳定成熟", "3.1优势显著", "6.1决策轻快"], "029-88997733"),
    ("榆林能源集团新能源有限公司", "A", ZW, "渠道", "工业制造", "光伏电站建设运营", "能源国企",
     "榆林市高新区明珠大道 88 号", "https://yulin-energy.example.com", ["1.1行业头部", "4.2重资产类", "6.2决策复杂"], "0912-3668899"),
    ("西安智汇软件科技有限公司", "B", LN, "客户介绍", "政事企服", "政企软件开发", "政府事业单位",
     "西安市高新区软件新城 F 座", "https://zhihui-soft.example.com", ["1.3专精特新", "2.2稳定成熟", "7.1招标采购"], "029-87654321"),
    ("咸阳康泰医疗器械有限公司", "B", LN, "展会", "健康医疗", "二类医疗器械销售", "医院与诊所",
     "咸阳市秦都区世纪大道 21 号", "https://kangtai-med.example.com", ["1.3专精特新", "2.1高速扩展", "5.1口碑良好"], "029-33112200"),
    ("西安秦岭精密制造有限公司", "B", LN, "客户介绍", "工业制造", "精密零部件加工", "装备制造企业",
     "西安市长安区航天大道 9 号", "https://qinling-mfg.example.com", ["1.3专精特新", "2.2稳定成熟", "4.1轻资产类"], "029-85663322"),
    ("宝鸡钛谷新材料科技有限公司", "B", ZW, "电话开发", "工业制造", "钛合金材料研发", "航空航天配套",
     "宝鸡市高新开发区钛城路 1 号", "https://taigu-nm.example.com", ["1.2细分冠军", "4.2重资产类", "3.1优势显著"], "0917-3366552"),
    ("西安博瑞电子科技有限公司", "C", LN, "社交活动", "工业制造", "消费电子代工", "品牌电商",
     "西安市未央区凤城八路 118 号", "https://borui-eco.example.com", ["1.3专精特新", "2.1高速扩展"], "029-86221100"),
    ("汉中生态农业开发有限公司", "C", ZW, "渠道", "消费服务", "有机农产品种植销售", "中高端家庭",
     "汉中市汉台区铺镇工业园", "https://hanzhong-eco.example.com", ["1.4小微玩家", "2.3收缩维稳", "5.2褒贬不一"], "0916-2213456"),
    ("陕西民生药业连锁有限公司", "C", LN, "渠道", "健康医疗", "医药零售连锁", "社区居民",
     "西安市碑林区长安北路 14 号", "", ["1.4小微玩家", "2.3收缩维稳", "7.1招标采购"], "029-85337755"),
    ("西咸新区文创投资有限公司", "C", ZW, "线上引流", "文旅酒店", "文创园区运营", "文旅企业",
     "西咸新区沣东新城统筹科技路", "https://xixian-wc.example.com", ["1.4小微玩家", "5.2褒贬不一"], "029-38006688"),
    ("甘肃星辰文教传媒有限公司", "D", ZW, "展会", "教育", "少儿素质教育", "6-15 岁家庭",
     "兰州市城关区庆阳路 128 号", "https://xingchen-edu.example.com", ["1.4小微玩家", "2.4行业低潮", "5.3负面较多"], "0931-8855660"),
]
C = {}
for i, (name, grade, owner, src, ind, main, group, addr, web, tags, phone) in enumerate(CUSTS):
    cu = CrmCustomer(
        name=name, grade=grade, owner_id=owner, created_by=owner,
        source=dv("customer_source", src), industry=dv("industry", ind),
        main_business=main, target_group=group, address=addr, website=web or None,
        profile_tags=[dv("customer_profile", t) for t in tags],
        phone=phone, status="active",
        created_at=datetime(2026, 8, 20) + timedelta(days=i * 4),
        updated_at=datetime(2026, 10, 8, 10, 0),
    )
    db.add(cu); db.flush(); C[name[:4]] = cu

# ---------- 联系人 18 ----------
CONTACTS = [
    ("拙见科技", "王一博", "决策人", "总经办", "M", "13911001001", ["1.1务实落地型", "10.3专业成就型"], True, []),
    ("拙见科技", "刘敏", "影响者", "品宣/企划部", "F", "13911001002", ["5.1强势主导型", "7.1学习意愿强"], False, []),
    ("陕西若拙", "赵工", "经办人", "信息/运维部", "M", "13922002001", ["1.1务实落地型", "8.1高效干练型"], True, []),
    ("陕西若拙", "孙悦", "影响者", "销售部", "F", "13922002002", ["6.2感性共情型", "9.1短期功利型"], False, []),
    ("榆林能源", "马总工", "决策人", "总经办", "M", "13933003001", ["2.1原则性极强", "3.1风险厌恶型"], True, []),
    ("西安智汇", "何经理", "经办人", "市场/营销部", "M", "13944004001", ["2.2灵活变通型", "9.2长期合作型"], True, []),
    ("咸阳康泰", "郑主任", "经办人", "行政/人事部", "F", "13955005001", ["4.2谨慎内敛型", "8.2审慎拖延型"], True, []),
    ("咸阳康泰", "钱总监", "决策人", "总经办", "M", "13955005002", ["1.1务实落地型", "6.1理性思辨型"], False, []),
    ("西安秦岭", "李多头", "经办人", "行政/人事部", "M", "13966006001", ["2.2灵活变通型", "9.2长期合作型"], True, ["西安博瑞"]),
    ("宝鸡钛谷", "周厂长", "决策人", "办公室", "M", "13977007001", ["5.1强势主导型", "10.1看重个人型"], True, []),
    ("宝鸡钛谷", "吴工", "经办人", "信息/运维部", "F", "13977007002", ["7.2思维固化型"], False, []),
    ("西安博瑞", "周海涛", "决策人", "总经办", "M", "13988008001", ["1.2理想主义型", "6.1理性思辨型"], True, []),
    ("汉中生态", "陈场长", "决策人", "办公室", "M", "13999009001", ["1.1务实落地型", "4.1直来直去型"], True, []),
    ("陕西民生", "吴芳", "经办人", "市场/营销部", "F", "13911101001", ["8.1高效干练型"], True, []),
    ("西咸新区", "冯总监", "经办人", "品宣/企划部", "F", "13911102001", ["7.1学习意愿强", "10.2追求团队型"], True, []),
    ("甘肃星辰", "马校长", "决策人", "办公室", "M", "13911103001", ["1.1务实落地型", "4.2谨慎内敛型"], True, []),
    ("榆林能源", "高部长", "经办人", "行政/人事部", "F", "13911104001", ["8.2审慎拖延型", "5.2温和被动型"], False, []),
    ("西安智汇", "杨主管", "经办人", "信息/运维部", "M", "13911105001", ["1.1务实落地型"], False, []),
]
CT = {}
GENDER = {"M": "M", "F": "F"}
for ckey, name, role, dept, gender, phone, tags, primary, extras in CONTACTS:
    ct = CrmContact(
        customer_id=C[ckey].id, name=name, phone=phone,
        title={"决策人": "总经理", "影响者": "市场总监", "经办人": "部门经理"}[role],
        gender=GENDER[gender],
        role=dv("contact_role", role), dept=dv("contact_dept", dept),
        profile_tags=[dv("contact_profile", t) for t in tags],
        is_primary=primary,
        extra_customer_ids=[C[e].id for e in extras] or None,
        created_at=datetime(2026, 8, 22, 14, 30),
    )
    db.add(ct); db.flush(); CT[name] = ct

# ---------- 商机 8 ----------
OPPS = [
    ("拙见科技·黄金版获客", "拙见科技", ZW, "谈判", "won", 15800, 66, ["CP002"], date(2026, 9, 20), True, None),
    ("拙见科技·舆情监测续购", "拙见科技", ZW, "方案", "open", 18800, 55, ["CP009"], date(2026, 10, 28), False, None),
    ("若拙智能·钻石版+出海GEO", "陕西若拙", ZW, "谈判", "open", 61600, 71, ["CP004", "CP005"], date(2026, 10, 25), False, None),
    ("榆林能源·知识图谱平台", "榆林能源", ZW, "报价", "open", 79600, 62, ["CP010", "CP006"], date(2026, 11, 5), False, None),
    ("智汇软件·白金版", "西安智汇", LN, "方案", "open", 36800, 58, ["CP003"], date(2026, 10, 30), False, None),
    ("秦岭精密·白银版", "西安秦岭", LN, "方案", "open", 12800, 69, ["CP001"], date(2026, 10, 30), False, None),
    ("博瑞电子·白金版", "西安博瑞", LN, "报价", "lost", 36800, 40, ["CP003"], date(2026, 9, 15), False, "预算削减，竞争对手低价切入"),
    ("民生药业·品牌诊断", "陕西民生", LN, "初访", "lost", 1800, 20, ["CP006"], date(2026, 8, 30), False, "需求不明确，决策链过长"),
]
O = {}
MAIN_CT = {"拙见科技": "王一博", "陕西若拙": "赵工", "榆林能源": "马总工", "西安智汇": "何经理",
           "咸阳康泰": "郑主任", "西安秦岭": "李多头", "宝鸡钛谷": "周厂长", "西安博瑞": "周海涛",
           "汉中生态": "陈场长", "陕西民生": "吴芳", "西咸新区": "冯总监", "甘肃星辰": "马校长"}
for name, cust, owner, stage, status, amount, win, prods, expected, won, lost in OPPS:
    op = CrmOpportunity(
        name=name, customer_id=C[cust].id, contact_id=CT[MAIN_CT[cust]].id,
        stage=dv("opp_stage", stage), status=status, amount=amount, win_rate=win,
        expected_date=expected, owner_id=owner, created_by=owner,
        product_ids=[P[c].id for c in prods],
        won_at=datetime(2026, 9, 22, 16, 0) if won else None,
        lost_reason=lost, created_at=datetime(2026, 8, 25, 9, 0),
        next_action="推进合同签署" if status == "open" else None,
    )
    db.add(op); db.flush(); O[name[:4]] = op

# ---------- 跟进 14 ----------
ACTS = [
    ("拙见科技", ZW, "电话", 32, "首次电话沟通，介绍 AI 获客方案价值，对方兴趣浓厚",
     ["发展趋势", "产品性能", "利益买点", "独特价值", "操作流程", "询问价格", "经营状况", "同业刺激", "分析行业", "共同话题", "接触同行", "明确角色", "投入历史"],
     ["A"] * 6, ["王一博"], "对方兴趣高，约线下深谈并准备方案", "约下周三上门演示"),
    ("拙见科技", ZW, "上门", 25, "上门演示黄金版，现场输出设计方案并谈定价格区间",
     ["发出邀约", "设计方案", "商务谈判"], ["A", "A", "B", "A", "B", "A"], ["王一博", "刘敏"], "推进合同签署", "法务审合同条款"),
    ("拙见科技", ZW, "微信", 15, "确认合同条款与付款安排，完成签约收款",
     ["签约收款"], ["A", "B", "A", "A", "A", "A"], ["刘敏"], None, "转介绍已交付售后服务"),
    ("陕西若拙", ZW, "会面", 20, "与信息部对齐出海 GEO 推广方案，技术细节确认",
     ["分析行业", "设计方案"], ["B", "B", "B", "A", "B", "A"], ["赵工", "孙悦"], "补充竞品对比材料后再约决策人", "周四前发对比材料"),
    ("陕西若拙", ZW, "电话", 6, "电话跟进决策进度，CTO 已基本认可方案",
     ["共同话题", "投入历史", "发出邀约"], ["A", "B", "B", "B", "A", "B"], ["赵工"], "约总经理终审", None),
    ("榆林能源", ZW, "上门", 18, "拜访总工办，了解知识图谱平台招标节奏",
     ["发展趋势", "分析行业", "明确角色", "询问价格"], ["B", "C", "B", "B", "B", "B"], ["马总工"], "等招标文件下来再报价", "11月前保持双周联系"),
    ("榆林能源", ZW, "电话", 5, "电话确认技术方案书已内部传阅，反馈积极",
     ["设计方案", "商务谈判"], ["B", "B", "A", "B", "B", "A"], ["高部长"], "准备投标材料", None),
    ("西安智汇", LN, "上门", 12, "演示白金版数据中台能力，对接信息科",
     ["产品性能", "操作流程", "设计方案"], ["A", "B", "A", "B", "A", "B"], ["何经理", "杨主管"], "等信息化预算批复", "月底前二次拜访"),
    ("咸阳康泰", LN, "电话", 9, "首次电话联系市场部，了解品牌诊断需求",
     ["发展趋势", "产品性能", "共同话题"], ["B", "B", "B", "B", "B", "A"], ["郑主任"], "等钱总监出差回来约拜访", None),
    ("咸阳康泰", LN, "上门", 3, "上门见钱总监，对方对 AI 品牌诊断很感兴趣",
     ["询问价格", "设计方案", "发出邀约"], ["A", "A", "A", "A", "B", "A"], ["钱总监", "郑主任"], "本周五前发报价单", "周五电话确认报价"),
    ("西安秦岭", LN, "电话", 4, "初步接触，了解精密加工行业获客痛点",
     ["发展趋势", "产品性能"], None, ["李多头"], "下次带同行业案例集", None),
    ("宝鸡钛谷", ZW, "上门", 22, "拜访钛谷工业园周厂长，介绍获客服务",
     ["产品性能", "独特价值", "经营状况"], ["C", "B", "B", "C", "B", "B"], ["周厂长", "吴工"], "对方预算有限先培育", None),
    ("西安博瑞", LN, "上门", 20, "报价后对方反馈预算不足，本轮丢单复盘",
     ["询问价格", "设计方案", "商务谈判"], ["C", "B", "B", "B", "C", "B"], ["周海涛"], "季度后回访", None),
    ("汉中生态", ZW, "电话", 8, "电话沟通有机农产品电商代运营需求",
     ["发展趋势", "共同话题", "明确角色"], ["B", "C", "B", "B", "C", "B"], ["陈场长"], "先发案例集给场长看", None),
]
OPP_BY_CUST = {"拙见科技": "拙见科技", "陕西若拙": "若拙智能", "榆林能源": "榆林能源", "西安智汇": "智汇软件",
               "咸阳康泰": "咸阳康泰", "西安秦岭": "秦岭精密", "宝鸡钛谷": "宝鸡钛谷", "西安博瑞": "博瑞电子", "汉中生态": "汉中生态"}
for cust, owner, method, days_ago, content, checklist, ratings, contacts, strategy, next_step in ACTS:
    codes = [dv("comm_checklist", c) for c in checklist]
    quality = None
    if ratings:
        cc, ca, cb = ratings.count("C"), ratings.count("A"), ratings.count("B")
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
        strategy=strategy, next_step=next_step,
        contact_ids=[CT[n].id for n in contacts], contact_id=CT[contacts[0]].id,
        opportunity_id=O[OPP_BY_CUST[cust]].id if OPP_BY_CUST.get(cust) in O else None,
        owner_id=owner,
        occurred_at=datetime(2026, 10, 10, 10, 0) - timedelta(days=days_ago),
        next_at=datetime(2026, 10, 12, 23, 59) if next_step and days_ago <= 3 else None,
    ))

# ---------- 订单 8 ----------
def mk_order(no, cust, opp_key, owner, prods_qty, amount, received, status, d, paid_date=None):
    main = prods_qty[0]
    o = CrmOrder(
        order_no=no, customer_id=C[cust].id, opportunity_id=O[opp_key].id if opp_key else None,
        contact_id=CT[MAIN_CT[cust]].id,
        product_id=P[main[0]].id, quantity=main[1],
        amount_before=amount, amount_after=amount, contract_amount=amount, received_amount=received,
        order_date=d,
        pay_status="paid" if paid_date else "unpaid",
        paid_at=datetime(paid_date.year, paid_date.month, paid_date.day, 15, 0) if paid_date else None,
        owner_id=owner, created_by=owner, created_at=datetime(d.year, d.month, d.day, 10, 0),
        remark="仿真 v2（三口径）",
    )
    db.add(o); db.flush()
    for code, qty in prods_qty:
        db.add(CrmOrderProduct(order_id=o.id, product_id=P[code].id, quantity=qty, price=float(P[code].sale_price)))
    return o


o1 = mk_order("HTBZ20260922-001", "拙见科技", "拙见科技", ZW, [("CP002", 1)], 15800, 15800, "paid", date(2026, 9, 22), date(2026, 9, 23)); o1.status = "completed"
o2 = mk_order("HTBZ20261009-001", "拙见科技", None, ZW, [("CP002", 1), ("CP005", 1)], 36600, 3000, "paid", date(2026, 10, 9), date(2026, 10, 10))
o3 = mk_order("HTBZ20261010-001", "陕西若拙", "若拙智能", ZW, [("CP004", 1), ("CP005", 1)], 61600, 20000, "pending_pay", date(2026, 10, 10))
o4 = mk_order("HTBZ20260928-001", "陕西民生", None, LN, [("CP001", 1)], 12800, 0, "draft", date(2026, 9, 28))
o5 = mk_order("HTBZ20260910-001", "榆林能源", None, ZW, [("CP010", 1)], 39800, 39800, "paid", date(2026, 9, 10), date(2026, 9, 12)); o5.status = "completed"
o6 = mk_order("HTBZ20261005-001", "咸阳康泰", None, LN, [("CP006", 1), ("CP007", 1)], 4800, 1800, "paid", date(2026, 10, 5), date(2026, 10, 6))
o7 = mk_order("HTBZ20261008-001", "西安智汇", None, LN, [("CP003", 1)], 36800, 0, "draft", date(2026, 10, 8))
o8 = mk_order("HTBZ20260918-001", "宝鸡钛谷", None, ZW, [("CP005", 1), ("CP007", 1)], 15800, 7900, "pending_pay", date(2026, 9, 18))

# ---------- 交付 6 ----------
DELS = [
    ("JF20260923-001", o1, "拙见科技", "after_sales", "delivered", "pioneer", date(2026, 9, 24), date(2026, 9, 30)),
    ("JF20261010-001", o2, "拙见科技", "executing", "delivering", "repurchase", date(2026, 10, 10), date(2026, 10, 16)),
    ("JF20261010-002", o3, "陕西若拙", "waiting", "pending", "pioneer", None, date(2026, 10, 20)),
    ("JF20260912-001", o5, "榆林能源", "long_term", "delivered", "pioneer", date(2026, 9, 13), date(2026, 9, 25)),
    ("JF20261006-001", o6, "咸阳康泰", "first_result", "delivering", "pioneer", date(2026, 10, 7), date(2026, 10, 12)),
    ("JF20260919-001", o8, "宝鸡钛谷", "collecting", "delivering", "pioneer", date(2026, 9, 20), date(2026, 10, 15)),
]
for no, o, cust, stage, status, cat, accepted, deliver in DELS:
    db.add(CrmDelivery(
        delivery_no=no, order_id=o.id, customer_id=C[cust].id,
        product_id=o.product_id, quantity=o.quantity,
        deliver_date=deliver, status=status, stage=stage,
        submitter_id=o.created_by, submit_at=o.created_at,
        accepted_at=datetime(accepted.year, accepted.month, accepted.day, 9, 30) if accepted else None,
        category=cat, is_auto=True, owner_id=WF,
        remark="自动交单生成（仿真 v2）",
    ))

# ---------- 动作模板 4 ----------
for name, atype, content, channels in [
    ("开荒首日电话", "电话", "您好，我是您的专属交付顾问，今天正式接手服务开通……（开荒 SOP 首日话术）", ["phone"]),
    ("复购季回访", "拜访", "服务满 90 天回访：使用数据回顾 + 新功能推荐 + 续费优惠……", ["phone", "wechat"]),
    ("续费提醒", "其他", "合同到期前 30 天提醒：发送使用报告与续费方案……", ["wechat"]),
    ("丢单激活", "礼品", "输单客户 6 个月后激活：行业案例礼包 + 新版方案邀请……", ["phone", "visit"]),
]:
    db.add(CrmActionTemplate(name=name, atype=dv("action_type", atype),
                             content_template=content, channels=channels, owner_id=WF))

# ---------- 线索 16 ----------
LEADS = [
    ("西安云拓网络科技-官网咨询", "官网", "new", "company", "13700110001", ZW, 0, "企业网络营销与建站服务", "https://yuntuo-net.example.com", "西安市高新区瞪羚谷 B 座 502", "官网表单：想了解黄金版，日均留资 30 条"),
    ("杨总-展会名片（咸阳餐饮连锁）", "展会", "new", "company", "13700110002", LN, 1, "餐饮连锁运营（8 家门店）", None, "咸阳市秦都区人民中路 66 号", "农高会换名片，关注本地获客"),
    ("兰州唯美婚庆-电话咨询", "电话开发", "new", "company", "0931-8811223", ZW, 2, "婚庆策划与跟拍服务", "https://weimei-wed.example.com", "兰州市七里河区西津西路 19 号", "婚庆旺季获客需求，预算敏感"),
    ("铜川耀州瓷文创-展会", "展会", "new", "company", "13809090202", LN, 3, "耀州瓷文创产品电商", None, "铜川市耀州区永安路 9 号", "文博会换名片，想做出海 GEO"),
    ("安康瀛湖旅游-官网咨询", "官网", "new", "company", "0915-3312233", ZW, 4, "景区运营与文旅营销", "https://yinghu-tour.example.com", "安康市汉滨区瀛湖大道 1 号", "官网留言：旺季引流，品牌诊断先行"),
    ("延安红色文化培训-电话开发", "电话开发", "new", "company", "13809090404", ZW, 5, "红色文化培训与研学", None, "延安市宝塔区大桥街 6 号", "培训机构获客成本高，需系统方案"),
    ("渭南合创商贸-老客转介绍", "转介绍", "new", "company", "13809090606", LN, 6, "日用百货批发贸易", "https://hechuang-trade.example.com", "渭南市临渭区东风大街 56 号", "老客户介绍，做出海 GEO 意向"),
    ("汉中金穗农业科技-转介绍", "转介绍", "working", "company", "13809090101", ZW, 2, "农业物联网监测", "https://jinsui-agri.example.com", "汉中市汉台区兴汉路 21 号", "民生药业吴芳转介绍，已电话两轮"),
    ("西安交大校友创业群-微信推广", "微信推广", "working", "personal", "13809090505", LN, 5, "校友创业项目孵化", None, None, "校友群引流 3 个意向，约线下"),
    ("宝鸡鑫源机械-转介绍", "转介绍", "working", "company", "13809090303", LN, 8, "机械零部件加工与出口", "https://xinyuan-mach.example.com", "宝鸡市渭滨区高新大道 128 号", "秦岭精密赵工转介绍，约下周上门"),
    ("延安绿动光伏-展会", "展会", "working", "company", "13809090707", ZW, 10, "分布式光伏安装", None, "延安市新区为民服务中心", "已发资料，等预算批复"),
    ("保险推销-误留资", "其他", "invalid", "personal", "13809090808", LN, 12, None, None, None, "对方实为同行推销，标记无效"),
    ("证券开户推销-误留资", "其他", "invalid", "personal", "13809090909", ZW, 15, None, None, None, "证券推销，无效"),
    ("王经理个人咨询", "微信推广", "invalid", "personal", "13809091010", LN, 18, None, None, None, "个人闲聊，无商业意向"),
    ("拙见科技-老客户复购咨询", "转介绍", "converted", "company", "029-88886666", ZW, 20, "AI 营销与获客服务", "https://zhuojian.example.com", "西安市雁塔区锦业路 1 号", "老客户加购，已转化（仿真转化示例）"),
    ("榆林能源-集团采购部推荐", "转介绍", "converted", "company", "0912-3668899", ZW, 22, "光伏电站建设运营", "https://yulin-energy.example.com", "榆林市高新区明珠大道 88 号", "集团推荐项目，已转化"),
]
for name, src, status, ctype, phone, owner, days_ago, main, web, addr, remark in LEADS:
    db.add(CrmLead(
        name=name, source=dv("lead_source", src), status=status,
        customer_type=ctype, phone=phone,
        main_business=main, website=web, address=addr,
        owner_id=owner, created_by=owner, remark=remark,
        converted_customer_id=C["拙见科技"].id if "拙见科技" in name else (C["榆林能源"].id if "榆林能源" in name else None),
        created_at=datetime(2026, 10, 10, 9, 0) - timedelta(days=days_ago),
    ))

# ---------- 通知 5 ----------
for uid, title, when in [
    (ZW, "单子来啦：跟单达标（进度 13/20，质量 A 级），建议转商机", datetime(2026, 9, 15, 11, 0)),
    (ZW, "订单 HTBZ20260922-001 已支付，交付单已自动生成", datetime(2026, 9, 23, 15, 0)),
    (LN, "单子来啦：跟单达标（勾到设计方案），建议转商机", datetime(2026, 10, 4, 16, 0)),
    (LN, "跟进提醒：咸阳康泰·周五电话确认报价", datetime(2026, 10, 9, 8, 30)),
    (WF, "交付临期提醒：JF20261006-001 将于 10-12 到期", datetime(2026, 10, 9, 8, 35)),
]:
    db.add(CrmNotification(user_id=uid, ntype="automation", title=title, link="/", created_at=when))

db.commit()
# 编号规则推进（防撞号：v2 用了 001..001 编号在多个日期段，取最大 seq）
db.query(CrmDocNumberRule).filter_by(doc_type="order").update({"current_seq": 8, "current_period": "202610"})
db.query(CrmDocNumberRule).filter_by(doc_type="delivery").update({"current_seq": 6, "current_period": "202610"})
db.commit()

print("v2 仿真完成：",
      "客户", db.query(CrmCustomer).count(),
      "联系人", db.query(CrmContact).count(),
      "产品", db.query(CrmProduct).count(),
      "商机", db.query(CrmOpportunity).count(),
      "跟进", db.query(CrmActivity).count(),
      "订单", db.query(CrmOrder).count(),
      "明细", db.query(CrmOrderProduct).count(),
      "交付", db.query(CrmDelivery).count(),
      "线索", db.query(CrmLead).count(),
      "模板", db.query(CrmActionTemplate).count(),
      "通知", db.query(CrmNotification).count())
