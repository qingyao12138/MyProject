# -*- coding: utf-8 -*-
"""
站点覆盖率体检（P0 诊断工具，只读，不写数据库）

原理：博达站群的栏目页会在分页条里直接写出「共 N 条」，
      抓一个栏目页就能拿到该栏目的文章总数，不必逐篇抓取。
      把所有栏目累加 = 该子站的正文页总量（分母）；
      再从 docs.jsonl 统计已抓数量（分子）。

用法：
    python tools/site_coverage.py                 # 全量体检
    python tools/site_coverage.py --only jwc      # 只查一个站
    python tools/site_coverage.py --limit 3       # 只查前 3 个站（试跑）
"""

import json
import os
import re
import ssl
import sys
import time
import random
import urllib.request
import urllib.error
from urllib.parse import urljoin, urlparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "campus_data", "10_覆盖率体检")
JSONL_PATHS = [
    os.path.join(ROOT, "campus_data", "01_主站语料_xync", "xync", "docs.jsonl"),
    os.path.join(ROOT, "campus_data", "02_部门子站语料_xync-subsites", "xync-subsites", "docs.jsonl"),
    os.path.join(ROOT, "campus_data", "09_权威链接补抓", "docs.jsonl"),
]

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")

CTX = ssl.create_default_context()
CTX.check_hostname = False
CTX.verify_mode = ssl.CERT_NONE

# 官方「教学机构」+「行政机构」清单（2026-10-29 取自 www.xync.edu.cn/jgsz/）
SITES = [
    # (类型, 名称, 首页)
    ("学院", "文学与传播学院", "https://wcy.xync.edu.cn"),
    ("学院", "数学与统计学院", "https://stxy.xync.edu.cn"),
    ("学院", "物理与电子工程学院", "https://wlydzgc.xync.edu.cn"),
    ("学院", "化学与化工学院", "https://chem.xync.edu.cn"),
    ("学院", "历史文化学院", "https://www.xync.edu.cn/lswhxy/"),
    ("学院", "地理与环境学院", "https://zyhj.xync.edu.cn"),
    ("学院", "外国语学院", "https://www.xync.edu.cn/wgyxyx/"),
    ("学院", "马克思主义学院", "https://marx.xync.edu.cn"),
    ("学院", "计算机学院", "https://jsjxy.xync.edu.cn"),
    ("学院", "体育学院", "https://tyx.xync.edu.cn"),
    ("学院", "美术学院", "https://ms.xync.edu.cn"),
    ("学院", "于右任书法学院", "https://yyrsfxy.xync.edu.cn"),
    ("学院", "音乐学院", "https://yyxy.xync.edu.cn"),
    ("学院", "教育科学学院", "https://jykxxy.xync.edu.cn"),
    ("学院", "经济与管理学院", "https://www.xync.edu.cn/jjglxy/"),
    ("学院", "设计学院", "https://design.xync.edu.cn"),
    ("学院", "秦都书院", "https://zyjs.xync.edu.cn"),
    ("部门", "教务处", "https://jwc.xync.edu.cn"),
    ("部门", "学生工作处", "https://xsc.xync.edu.cn"),
    ("部门", "后勤保障与安全保卫处", "https://bwc.xync.edu.cn"),
    ("部门", "财务与资产管理处", "https://cwc.xync.edu.cn"),
    ("部门", "招生工作办公室", "https://zsb.xync.edu.cn"),
    ("部门", "就业指导中心", "https://job.xync.edu.cn"),
    ("部门", "科学研究处", "https://kjc.xync.edu.cn"),
    ("部门", "人事处", "https://rsc.xync.edu.cn"),
    ("部门", "发展规划与社会合作处", "https://fsc.xync.edu.cn"),
    ("部门", "信息化建设与数据管理处", "https://nic.xync.edu.cn"),
    ("部门", "教学质量评估中心", "https://pjb.xync.edu.cn"),
    ("部门", "审计处", "https://sjc.xync.edu.cn"),
    ("部门", "基建处", "https://jjc.xync.edu.cn"),
    ("部门", "离退休工作处", "https://ltc.xync.edu.cn"),
    ("部门", "国际交流处", "https://gjjlc.xync.edu.cn"),
]

SKIP_PAT = re.compile(r"(dfiles|_sitegray|system|\.css|\.js|\.jpg|\.png|\.gif|"
                      r"javascript:|mailto:|#|info/\d+/\d+\.htm|\.pdf|\.doc|\.xls)", re.I)
COL_RE = re.compile(r"共\s*(\d+)\s*条")
PAGE_RE = re.compile(r"共\s*(\d+)\s*页")


def fetch(url, timeout=15):
    req = urllib.request.Request(url, headers={
        "User-Agent": UA,
        "Accept-Language": "zh-CN,zh;q=0.9",
        "Referer": url,
    })
    with urllib.request.urlopen(req, timeout=timeout, context=CTX) as r:
        raw = r.read()
    for enc in ("utf-8", "gbk", "gb18030"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", "ignore")


def same_site(url, base_host):
    h = urlparse(url).netloc
    return h == "" or h == base_host


def collect_columns(html, base):
    """从首页里挑出候选栏目页（相对路径 .htm，排除文章页/资源）"""
    cands = []
    for m in re.finditer(r'href=["\']([^"\']+)["\']', html):
        href = m.group(1).strip()
        if SKIP_PAT.search(href):
            continue
        if not href.endswith((".htm", ".html")):
            continue
        full = urljoin(base, href)
        if urlparse(full).netloc != urlparse(base).netloc:
            continue
        if full.rstrip("/") == base.rstrip("/"):
            continue
        if full not in cands:
            cands.append(full)
    return cands


def probe_site(kind, name, home):
    """BFS 发现栏目页，按 cat_id 去重汇总（同一栏目多入口只算一次）"""
    base = home if home.endswith("/") else home + "/"
    host = urlparse(base).netloc
    rec = {"kind": kind, "name": name, "home": home, "host": host,
           "columns": [], "total": 0, "ok": False, "err": ""}

    seen = set()
    queue = [base]
    cols = {}          # cat_id -> (条数, 来源url)
    visited = 0
    while queue and visited < 70:
        u = queue.pop(0)
        if u in seen:
            continue
        seen.add(u)
        try:
            h = fetch(u)
        except Exception:
            continue
        visited += 1

        m = COL_RE.search(h)
        cids = re.findall(r"/info/(\d+)/(\d+)\.htm", h)
        if cids:
            # A 型模板直接写「共 N 条」；B 型只有「共 N 页」，需按每页条数换算
            if m:
                n = int(m.group(1))
            else:
                pm = PAGE_RE.search(h)
                per = max(len(set(cids)), 1)
                n = int(pm.group(1)) * per if pm else per
            if n > 0:
                cid = max(set(c[0] for c in cids), key=[c[0] for c in cids].count)
                if n > cols.get(cid, (0, ""))[0]:
                    cols[cid] = (n, u)

        if visited % 8 == 0:
            time.sleep(random.uniform(0.1, 0.25))
        for nu in collect_columns(h, base):
            if nu not in seen and len(queue) < 160:
                queue.append(nu)

    rec["columns"] = [{"cat_id": k, "count": v[0], "url": v[1]} for k, v in cols.items()]
    rec["total"] = sum(v[0] for v in cols.values())
    rec["ok"] = len(cols) > 0
    if not rec["ok"]:
        rec["err"] = "遍历 %d 页后仍未找到栏目列表页" % visited
    return rec


def load_crawled():
    """收集已抓 URL（去重），返回 url 列表"""
    urls = set()
    for p in JSONL_PATHS:
        if not os.path.exists(p):
            continue
        with open(p, encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if not line:
                    continue
                try:
                    r = json.loads(line)
                except Exception:
                    continue
                u = (r.get("url") or "").split("#")[0]
                if u.startswith("http"):
                    urls.add(u)
    return urls


def count_for(urls, home):
    """按 host + 路径前缀匹配已抓数量（学院可能共用 www 域名，必须看路径）"""
    p = urlparse(home if home.endswith("/") else home + "/")
    host, prefix = p.netloc, p.path
    n = 0
    for u in urls:
        q = urlparse(u)
        if q.netloc != host:
            continue
        if prefix and prefix != "/" and not q.path.startswith(prefix):
            continue
        n += 1
    return n


def main():
    args = sys.argv[1:]
    only = ""
    limit = 0
    for i, a in enumerate(args):
        if a == "--only" and i + 1 < len(args):
            only = args[i + 1]
        if a == "--limit" and i + 1 < len(args):
            limit = int(args[i + 1])

    sites = SITES
    if only:
        sites = [s for s in sites if only in s[2] or only in s[1]]
    if limit:
        sites = sites[:limit]

    print("体检 %d 个站点，限速 0.25~0.55s/请求\n" % len(sites))
    results = []
    for k, (kind, name, home) in enumerate(sites, 1):
        rec = probe_site(kind, name, home)
        results.append(rec)
        flag = "OK " if rec["ok"] else "ERR"
        print("[%2d/%2d] %s %-22s 栏目%2d  正文页 %5d  %s" % (
            k, len(sites), flag, name, len(rec["columns"]), rec["total"], rec["err"]))
        sys.stdout.flush()

    crawled = load_crawled()
    os.makedirs(OUT_DIR, exist_ok=True)

    # 汇总
    rows = []
    for r in results:
        got = count_for(crawled, r["home"])
        rows.append({
            "kind": r["kind"], "name": r["name"], "host": r["host"],
            "online": r["total"], "crawled": got,
            "rate": round(got / r["total"], 4) if r["total"] else 0.0,
            "ok": r["ok"], "err": r["err"],
            "columns": len(r["columns"]),
        })

    out = {"generated_at": time.strftime("%Y-%m-%d %H:%M:%S"),
           "sites": rows, "raw": results}
    with open(os.path.join(OUT_DIR, "coverage.json"), "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=2)

    tot_online = sum(x["online"] for x in rows)
    tot_got = sum(x["crawled"] for x in rows)
    print("\n" + "=" * 62)
    print("站点 %d 个；官网可统计正文页 %d；已抓 %d；整体覆盖 %.1f%%" % (
        len(rows), tot_online, tot_got,
        100.0 * tot_got / tot_online if tot_online else 0))
    print("结果已写入 %s" % os.path.join(OUT_DIR, "coverage.json"))


if __name__ == "__main__":
    main()
