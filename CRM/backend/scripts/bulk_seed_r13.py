# -*- coding: utf-8 -*-
"""R13 仿真数据批量生成器（每表约 100 条，走 API 全链路校验/富化/自动化）。

用法：
  本地： python bulk_seed_r13.py --base http://127.0.0.1:8080/api/v1 --password zj123456
  线上： 先上传到服务器，再在 api 容器内跑：
         docker exec crm-api python /app/scripts/bulk_seed_r13.py --base http://127.0.0.1:8000/api/v1 --password <线上密码>
  小批量试跑加 --scale 0.05（每表 5 条）。

数据分配：客户/联系人/跟进/商机/订单/交付 轮流用 sales 账号（zhangwei/lina）创建——归属分散；
商机转化部分转订单（约 60%），订单再转交付（约 80%），形成完整漏斗。
"""

import argparse
import json
import random
import urllib.request

random.seed(20261014)

BASE = "http://127.0.0.1:8080/api/v1"
PASSWORD = "zj123456"
SCALE = 1.0
FAILURES: list = []  # 接口失败留痕（末尾汇总打印，便于定位）

CITY = ["西安", "咸阳", "宝鸡", "渭南", "汉中", "榆林", "延安", "安康", "商洛", "铜川"]
PRE = ["智汇", "云拓", "秦岭", "亿达", "恒盛", "创新", "德睿", "博远", "天泽", "光启", "锐捷", "嘉和", "盛世", "华创", "领航"]
SUF = ["科技", "信息", "网络", "智能", "数据", "软件", "传媒", "商贸", "制造", "实业"]
INDUSTRY = ["finance", "manufacturing", "retail", "service", "construction", "education", "medical", "other", "gov_enterprise", "public_utility", "consumer_service", "healthcare"]
SOURCE = ["direct", "referral", "partner", "other", "exhibition", "cold_call", "website", "wechat_ads"]
PROFILE = ["c1_1", "c1_2", "c1_3", "c1_4", "c2_1", "c2_2", "c3_1", "c3_3", "c4_1", "c4_2", "c5_1", "c5_2", "c6_1", "c6_2", "c7_1", "c7_3", "c8_1", "c8_3", "c9_1", "c9_3", "c9_8"]
MAIN = ["AI 获客服务", "企业数字化转型咨询", "品牌营销策划", "软件开发外包", "电商运营代管", "财税代理服务", "智能制造升级", "本地生活服务", "医患管理 SaaS", "政企信息化集成"]

SURNAMES = "王李张刘陈杨赵黄周吴徐孙马朱胡郭何高林罗"
GIVEN = ["总监", "经理", "主管", "工", "工", "工", "老师", "博士", "董事长", "秘书"]
ROLES = ["decision_maker", "owner", "handler", "influencer"]
# 部门取值须与字典 contact_dept 一致（否则界面显示原始码）
DEPTS = ["it_ops", "marketing", "admin_hr", "sales", "office", "branding"]
C_PROFILE = ["t1_1", "t1_2", "t2_1", "t3_1", "t4_1", "t5_1", "t6_1", "t7_1", "t8_1", "t9_1", "t10_1"]

METHODS = ["phone", "wechat", "visit", "meeting", "email"]
TOPICS = ["i1", "i2", "i3", "i5", "i6", "i10", "i14", "i15"]
RATINGS = ["A", "B", "C"]
STRATEGIES = ["对方关注价格，下次带方案报价", "决策人在外地，等回来约面谈", "已发案例集，三天后电话跟进", "竞品在对比，准备差异化材料", "预算走流程，月底前确认", "技术负责人有疑虑，安排工程师对接"]
NEXT_STEPS = ["周五前发报价单", "下周上门演示", "约总经理终审", "发同行业案例", "等待招标结果", "安排产品试用"]

LEAD_SOURCES = ["website", "referral", "exhibition", "wechat_ads", "cold_call"]
LEAD_MAIN = ["企业建站", "小程序开发", "财税咨询", "抖音代运营", "人事系统", "展会获客"]

PRODUCT_TPL = [
    ("standard", 6800, 2100), ("standard", 12800, 4200), ("standard", 19800, 6600), ("standard", 29800, 9800),
    ("service", 8800, 2400), ("service", 15800, 4600), ("service", 36800, 12000),
    ("custom", 50000, 18000), ("custom", 88000, 30000),
]


def req(path, data=None, method="GET", token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    r = urllib.request.Request(
        BASE + path,
        data=json.dumps(data).encode() if data is not None else None,
        headers=headers,
        method=method if (data is not None or method != "GET") else "GET",
    )
    try:
        return json.load(urllib.request.urlopen(r))
    except urllib.error.HTTPError as e:
        try:
            body = json.loads(e.read().decode()[:300])
        except Exception:
            body = {"_error": e.code}
        FAILURES.append((method, path, e.code, body))
        return body
    except Exception as e:  # 网络/解析异常也记录，便于定位
        FAILURES.append((method, path, "EXC", str(e)[:200]))
        return {"_error": str(e)[:200]}


def main():
    global BASE, PASSWORD, SCALE
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=BASE)
    ap.add_argument("--password", default=PASSWORD)
    ap.add_argument("--scale", type=float, default=1.0)
    ap.add_argument("--sales-password", default="Demo!2026", help="销售/主管演示账号密码（admin 用 --password）")
    args = ap.parse_args()
    BASE, PASSWORD, SCALE = args.base.rstrip("/"), args.password, args.scale
    N = max(1, int(100 * SCALE))

    tokens = {}
    for u in ("admin", "zhangwei", "lina", "chenjie"):
        # admin 用 --password；演示账号（销售）用 --sales-password，实现归属分散
        pw = PASSWORD if u == "admin" else args.sales_password
        t = req("/auth/login", {"username": u, "password": pw}, "POST").get("access_token")
        if t:
            tokens[u] = t
    assert tokens, "登录失败（检查 --password）"
    users = [u for u in tokens if u != "admin"]  # 业务数据分给销售/主管
    admin_tok = tokens.get("admin") or tokens[users[0]]  # 产品库写权限需要 admin/ops
    print("accounts:", list(tokens.keys()))

    # ---- 产品（补齐到 N 个） ----
    tok0 = tokens[users[0]]
    tok_admin = admin_tok
    existing = req("/products?page_size=100", token=tok0).get("items", [])
    have = len(existing)
    made = 0
    for i in range(max(0, N - have)):
        # 重跑防重：编号按已有数递增
        ptype, price, cost = PRODUCT_TPL[i % len(PRODUCT_TPL)]
        p = req("/products", {
            "code": f"SIM{1000 + have + i}", "name": f"仿真产品·{['获客', '舆情', '建站', '代运营', '财税', '人事', 'CRM', 'OA', '数据大屏', '私有化'][i % 10]}{i:03d}",
            "ptype": ptype, "sale_price": price + random.randint(-500, 500), "cost_price": cost,
            "description": f"仿真产品 {i + 1}：面向{random.choice(['中小企业', '集团客户', '政企单位'])}的{random.choice(MAIN)}方案",
        }, "POST", tok_admin)
        if p.get("id"):
            made += 1
    presp = req("/products?page_size=100", token=tok_admin)
    products = [x["id"] for x in presp.get("items", [])]
    if not products:
        print("products 回读异常:", json.dumps(presp, ensure_ascii=False)[:200])
    print(f"products: 已有 {have}，新增 {made}，共 {len(products)}")

    # ---- 线索池 ----
    made = 0
    for i in range(N):
        u = users[i % len(users)]
        lead = req("/leads", {
            "name": f"{random.choice(CITY)}{random.choice(PRE)}{random.choice(SUF)}-{['官网咨询', '展会名片', '朋友介绍', '广告留资'][i % 4]}{i:03d}{random.randint(10, 99)}",
            "phone": f"13{random.randint(3, 9)}{random.randint(10000000, 99999999)}",
            "source": LEAD_SOURCES[i % len(LEAD_SOURCES)],
            "main_business": LEAD_MAIN[i % len(LEAD_MAIN)] + f"#{random.randint(1000, 9999)}",
        }, "POST", tokens[u])
        if lead.get("id"):
            made += 1
    print(f"leads: 新增 {made}")

    # ---- 客户（含联系人） ----
    customers = []  # (id, owner_user)
    for i in range(N):
        u = users[i % len(users)]
        c = req("/customers", {
            "name": f"{random.choice(CITY)}{random.choice(PRE)}{random.choice(SUF)}有限公司",
            "source": SOURCE[i % len(SOURCE)], "industry": INDUSTRY[i % len(INDUSTRY)],
            "main_business": MAIN[i % len(MAIN)],
            "target_group": random.choice(["中小企业主", "集团采购部", "政企信息中心", "连锁品牌运营"]),
            "address": f"{random.choice(CITY)}市高新区科技路 {random.randint(1, 300)} 号",
            "website": f"www.sim{i:03d}.example.com",
            "profile_tags": random.sample(PROFILE, random.randint(2, 5)),
        }, "POST", tokens[u])
        if c.get("item", {}).get("id"):
            cid = c["item"]["id"]
            customers.append((cid, u))
            # 联系人 1~3 个
            for j in range(random.randint(1, 3)):
                req(f"/customers/{cid}/contacts", {
                    "name": random.choice(SURNAMES) + random.choice(GIVEN),
                    "phone": f"139{random.randint(10000000, 99999999)}",
                    "wechat": f"wx_sim_{random.randint(1000, 9999)}",
                    "role": ROLES[j % len(ROLES)], "dept": DEPTS[j % len(DEPTS)],
                    "title": random.choice(["总经理", "信息总监", "采购经理", "财务主管", "技术负责人"]),
                    "gender": random.choice(["M", "F"]),
                    "profile_tags": random.sample(C_PROFILE, random.randint(0, 3)),
                }, "POST", tokens[u])
    print(f"customers: 新增 {len(customers)}")

    # ---- 跟进（每客户 1~3 条，累计口径勾话题） ----
    made = 0
    for cid, u in customers:
        acc = []
        for j in range(random.randint(1, 3)):
            acc += random.sample(TOPICS, random.randint(1, 3))
            acc = list(dict.fromkeys(acc))
            a = req("/activities", {
                "method": METHODS[j % len(METHODS)], "customer_id": cid,
                "checklist": acc,
                "rating_urgency": random.choice(RATINGS), "rating_funding": random.choice(RATINGS),
                "rating_decision": random.choice(RATINGS), "rating_company": random.choice(RATINGS),
                "rating_product": random.choice(RATINGS), "rating_personal": random.choice(RATINGS),
                "quality": random.choice(RATINGS),
                "strategy": random.choice(STRATEGIES), "next_step": random.choice(NEXT_STEPS),
            }, "POST", tokens[u])
            if a.get("id"):
                made += 1
    print(f"activities: 新增 {made}")

    # ---- 商机 ----
    opps = []
    for cid, u in customers[: int(len(customers) * 1.0)]:
        if random.random() < 0.85:
            o = req("/opportunities", {
                "customer_id": cid,
                "amount": random.choice([8800, 12800, 19800, 36800, 50000, 88000, 128000]),
                "product_ids": random.sample(products, 1),
                "priority": random.choice(["high", "medium", "low"]),
                "win_rate": random.randint(10, 95),
                "expected_date": f"2026-{random.randint(11, 12)}-{random.randint(1, 28):02d}",
            }, "POST", tokens[u])
            if o.get("id"):
                opps.append((o["id"], u))
    print(f"opportunities: 新增 {len(opps)}")

    # ---- 订单（约 60% 商机转订单）→ 交付（约 80%） ----
    orders_made = deliveries_made = 0
    for oid, u in opps:
        if random.random() < 0.6:
            # 注意：不要传 amount_before/amount_after=0——服务端「折后金额必须大于 0」会直接拒单。
            # 省略这两个键，由后端按商机金额（opp.amount）自动带入，保证 >0。
            od = req(f"/opportunities/{oid}/to-order", {
                "mode": "create", "product_id": random.choice(products), "quantity": 1,
                "contract_amount": random.choice([12800, 19800, 36800, 50000, 88000]),
                "received_amount": random.choice([0, 5000, 10000, 20000]),
            }, "POST", tokens[u])
            order_id = (od.get("order") or {}).get("id")
            if order_id:
                orders_made += 1
                if random.random() < 0.8:
                    d = req(f"/orders/{order_id}/to-delivery", {}, "POST", tokens[u])
                    if d.get("delivery_no"):
                        deliveries_made += 1
    print(f"orders: 新增 {orders_made}，deliveries: 新增 {deliveries_made}")

    # ---- 汇总（用 admin 令牌统计，口径=全量，不受单账号数据权限限制） ----
    for name, path in [("customers", "/customers"), ("contacts", "/contacts"), ("activities", "/activities"),
                       ("opportunities", "/opportunities"), ("orders", "/orders"), ("products", "/products"),
                       ("deliveries", "/deliveries"), ("leads", "/leads")]:
        total = req(path + "?page_size=1", token=tok_admin).get("total")
        print(f"TOTAL {name}: {total}")

    if FAILURES:
        print(f"\n!! 失败请求 {len(FAILURES)} 条，前 8 条：")
        for method, path, code, body in FAILURES[:8]:
            print(f"   [{code}] {method} {path} → {json.dumps(body, ensure_ascii=False)[:160]}")
        # 按接口聚合，便于一眼看出是哪一步在批量失败
        from collections import Counter
        agg = Counter(f"{code} {method} {path.split('?')[0]}" for method, path, code, _ in FAILURES)
        print("   聚合：")
        for k, v in agg.most_common():
            print(f"     ×{v}  {k}")
    else:
        print("\n全部请求成功（0 失败）")


if __name__ == "__main__":
    main()
