"""P4 验收 1 压测：2 万客户 + 5 万订单，列表页 P95 < 500ms。

用法（容器起好后）：python perf_test.py
直连 MySQL 灌数 → HTTP 采样列表接口 → 输出 P50/P95。
"""

import json
import random
import statistics
import time
import urllib.request

BASE = "http://localhost:8080/api/v1"
N_CUSTOMERS = 20000
N_ORDERS = 50000
SAMPLES = 30  # 每接口采样次数


def login():
    req = urllib.request.Request(
        BASE + "/auth/login",
        data=json.dumps({"username": "admin", "password": "admin123"}).encode(),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)["access_token"]


def get(path, token, params=""):
    req = urllib.request.Request(
        BASE + path + params, headers={"Authorization": f"Bearer {token}"}
    )
    t0 = time.perf_counter()
    with urllib.request.urlopen(req, timeout=30) as r:
        r.read()
    return (time.perf_counter() - t0) * 1000


def seed():
    """经 MySQL 容器直接灌数（比 API 快 3 个量级）。"""
    import subprocess

    # 位值展开：a + 10b + 100c + 1000d + 10000e + 1 → 1..N 连续无碰撞
    digits_10 = "(SELECT 0 n UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4" \
                " UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9)"
    sql = f"""
    INSERT INTO crm_customers (name, source, industry, grade, status, customer_type,
        is_oem, owner_id, created_by, created_at, updated_at)
    SELECT CONCAT('perf-cust-', seq), ELT(1 + seq MOD 3, 'referral','direct','partner'),
        ELT(1 + seq MOD 7, 'finance','manufacturing','retail','service','construction','education','medical'),
        ELT(1 + seq MOD 4, 'A','B','C','D'), 'active', 'company', 0, 1, 1, NOW(), NOW()
    FROM (
        SELECT (a.n + b.n*10 + c.n*100 + d.n*1000 + e.n*10000 + 1) AS seq
        FROM {digits_10} a, {digits_10} b, {digits_10} c, {digits_10} d,
             (SELECT 0 n UNION SELECT 1) e
        LIMIT {N_CUSTOMERS}
    ) nums
    WHERE NOT EXISTS (SELECT 1 FROM crm_customers WHERE name = CONCAT('perf-cust-', seq));
    """
    sql2 = f"""
    INSERT INTO crm_orders (order_no, customer_id, product_id, quantity,
        amount_before, amount_after, order_date, pay_status,
        owner_id, created_by, created_at, updated_at)
    SELECT CONCAT('PERF-', LPAD(seq, 6, '0')),
        (SELECT id FROM crm_customers WHERE name = CONCAT('perf-cust-', 1 + seq MOD {N_CUSTOMERS})),
        1, 1, 100, 90, CURDATE(), 'paid', 1, 1, NOW(), NOW()
    FROM (
        SELECT (a.n + b.n*10 + c.n*100 + d.n*1000 + e.n*10000 + 1) AS seq
        FROM {digits_10} a, {digits_10} b, {digits_10} c, {digits_10} d,
             (SELECT 0 n UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4) e
        LIMIT {N_ORDERS}
    ) nums
    WHERE NOT EXISTS (SELECT 1 FROM crm_orders WHERE order_no = CONCAT('PERF-', LPAD(seq, 6, '0')));
    """
    for name, stmt in (("customers", sql), ("orders", sql2)):
        p = subprocess.run(
            ["docker", "exec", "-i", "crm-mysql", "mysql", "-uroot", "-pcrm_root_2026",
             "--default-character-set=utf8mb4", "crm_geo"],
            input=stmt.encode(), capture_output=True,
        )
        if p.returncode != 0:
            print(f"seed {name} error: {p.stderr.decode()[:300]}")
        else:
            print(f"seed {name} ok")


def measure(token):
    results = {}
    for label, path, params in [
        ("customers", "/customers", "?page=1&page_size=20"),
        ("orders", "/orders", "?page=1&page_size=20"),
        ("leads", "/leads", "?page=1&page_size=20"),
        ("stats", "/dashboard/stats", ""),
    ]:
        times = []
        for _ in range(SAMPLES):
            times.append(get(path, token, params))
            time.sleep(0.02)
        times.sort()
        p50 = statistics.median(times)
        p95 = times[int(len(times) * 0.95) - 1]
        results[label] = (p50, p95)
        flag = "OK " if p95 < 500 else "FAIL"
        print(f"[{flag}] {label:10s} P50={p50:6.1f}ms  P95={p95:6.1f}ms")
    return results


if __name__ == "__main__":
    print(f"== seeding {N_CUSTOMERS} customers + {N_ORDERS} orders ==")
    seed()
    token = login()
    print(f"== measuring ({SAMPLES} samples per endpoint) ==")
    results = measure(token)
    failed = [k for k, (_, p95) in results.items() if p95 >= 500]
    print("P95 ALL < 500ms — ACCEPTANCE #1 OK" if not failed else f"OVER BUDGET: {failed}")
