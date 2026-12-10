# -*- coding: utf-8 -*-
"""线索池仿真数据二轮：补全既有线索的 主营/官网/地址，追加新线索。"""
from datetime import datetime, timedelta

from app.db.session import SessionLocal
from app.models.lead import CrmLead
from app.models.sys import SysDictOption

db = SessionLocal()
ZW, LN = 25, 26


def dv(dtype, label):
    return db.query(SysDictOption).filter_by(dict_type=dtype, label=label).first().value


now = datetime(2026, 10, 10, 9, 0)

# 1) 既有 8 条补全新字段
FILL = {
    "云拓": ("企业网络营销与建站服务", "https://yuntuo-net.example.com", "西安市高新区瞪羚谷 B 座 502"),
    "杨总": ("餐饮连锁运营（8 家门店）", None, "咸阳市秦都区人民中路 66 号"),
    "唯美婚庆": ("婚庆策划与跟拍服务", "https://weimei-wed.example.com", "兰州市七里河区西津西路 19 号"),
    "个人号": (None, None, None),
    "鑫源机械": ("机械零部件加工与出口", "https://xinyuan-mach.example.com", "宝鸡市渭滨区高新大道 128 号"),
    "合创商贸": ("日用百货批发贸易", "https://hechuang-trade.example.com", "渭南市临渭区东风大街 56 号"),
    "拙见科技": ("AI 营销与获客服务", "https://zhuojian.example.com", "西安市雁塔区锦业路 1 号"),
    "保险推销": (None, None, None),
}
for lead in db.query(CrmLead).all():
    for key, (main, web, addr) in FILL.items():
        if key in lead.name:
            lead.main_business = main
            lead.website = web
            lead.address = addr
            break

# 2) 追加 5 条新线索（全字段）
NEW = [
    ("汉中金穗农业科技-转介绍", "转介绍", "working", "company", "13809090101", ZW, 2,
     "农业物联网监测", "https://jinsui-agri.example.com", "汉中市汉台区兴汉路 21 号",
     "民生药业吴芳转介绍，看过白银版案例，本周三电话会"),
    ("铜川耀州瓷文创-展会", "展会", "new", "company", "13809090202", LN, 1,
     "耀州瓷文创产品电商", None, "铜川市耀州区永安路 9 号",
     "文博会换名片，想做出海 GEO 推广非遗瓷器"),
    ("安康瀛湖旅游-官网咨询", "官网", "new", "company", "0915-3312233", ZW, 1,
     "景区运营与文旅营销", "https://yinghu-tour.example.com", "安康市汉滨区瀛湖大道 1 号",
     "官网留言：旺季引流需求，关注 AI 品牌诊断先行"),
    ("延安红色文化培训-电话开发", "电话开发", "new", "company", "13809090404", ZW, 0,
     "红色文化培训与研学", None, "延安市宝塔区大桥街 6 号",
     "培训机构获客成本高，需系统方案，先发资料包"),
    ("西安交大校友创业群-微信推广", "微信推广", "working", "personal", "13809090505", LN, 5,
     "校友创业项目孵化", None, None,
     "校友群引流 3 个意向，其中一个做 AI 官网宣发版，已约线下"),
]
for name, src, status, ctype, phone, owner, days_ago, main, web, addr, remark in NEW:
    db.add(CrmLead(
        name=name, source=dv("lead_source", src), status=status,
        customer_type=ctype, phone=phone,
        main_business=main, website=web, address=addr,
        owner_id=owner, created_by=owner, remark=remark,
        created_at=now - timedelta(days=days_ago),
    ))

db.commit()
total = db.query(CrmLead).count()
filled = db.query(CrmLead).filter(CrmLead.main_business.isnot(None)).count()
print(f"线索总数 {total}，含主营字段 {filled}")
