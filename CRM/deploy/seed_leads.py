# -*- coding: utf-8 -*-
"""线索池仿真数据（一次性）：new/working/converted/invalid 全形态。"""
from datetime import datetime, timedelta

from app.db.session import SessionLocal
from app.models.lead import CrmLead
from app.models.customer import CrmCustomer
from app.models.sys import SysDictOption

db = SessionLocal()
ZW, LN = 25, 26  # 张伟/李娜


def dv(dtype, label):
    return db.query(SysDictOption).filter_by(dict_type=dtype, label=label).first().value


now = datetime(2026, 10, 10, 9, 0)
LEADS = [
    # 新线索（销售待认领/跟进）
    ("西安云拓网络科技-官网咨询", "官网", "new", "company", "13700110001", None, ZW, 0,
     "官网表单留言：想了解 AI 获客黄金版，日均留资 30 条"),
    ("杨总-展会名片（咸阳餐饮连锁）", "展会", "new", "company", "13700110002", "yangzong-cy", LN, 1,
     "杨陵农高会换名片，咸阳 8 家连锁餐饮，关注本地获客"),
    ("兰州唯美婚庆-电话咨询", "电话开发", "new", "company", "0931-8811223", None, ZW, 3,
     "婚庆行业旺季获客需求，预算敏感"),
    ("个人号-微信推广引流", "微信推广", "new", "personal", "13700110004", "wm-geo-668", ZW, 4,
     "短视频评论区引流来的个人咨询，先发资料"),
    # 跟进中
    ("宝鸡鑫源机械-转介绍", "转介绍", "working", "company", "13700110005", None, LN, 6,
     "秦岭精密赵工转介绍，已电话两轮，约下周上门"),
    ("渭南合创商贸-官网咨询", "官网", "working", "company", "13700110006", None, ZW, 8,
     "商贸公司想做出海 GEO，已发方案初稿，等老板回国"),
    # 已转化（回填到拙见科技——演示完整转化链路）
    ("拙见科技-老客户复购咨询", "转介绍", "converted", "company", "029-88886666", None, ZW, 20,
     "老客户主动咨询加购，已转化为客户并建联系人"),
    # 无效
    ("保险推销-误留资", "其他", "invalid", "personal", "13700110008", None, LN, 12,
     "对方实为同行推销保险线索，标记无效"),
]

zhuojian = db.query(CrmCustomer).filter(CrmCustomer.name.like("拙见科技%")).first()
for name, src, status, ctype, phone, wechat, owner, days_ago, remark in LEADS:
    db.add(CrmLead(
        name=name, source=dv("lead_source", src), status=status,
        customer_type=ctype, phone=phone, wechat=wechat,
        owner_id=owner, created_by=owner, remark=remark,
        converted_customer_id=zhuojian.id if status == "converted" else None,
        created_at=now - timedelta(days=days_ago),
    ))
db.commit()
print("线索仿真完成：", db.query(CrmLead).count(), "条")
from sqlalchemy import func
for st, cnt in db.query(CrmLead.status, func.count()).group_by(CrmLead.status).all():
    print(" ", st, cnt)
