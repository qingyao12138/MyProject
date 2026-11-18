#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""给「同名但不同内容」的文档补上可区分的标题。

背景
----
库里有 94 组「同名文件」，合计 228 篇。第一反应是重复导入，核查后发现不是：
`通知公告_tzgg.txt` 的 9 份来自 9 个不同栏目的抓取，内容哈希各不相同。
问题出在抓取器跨批次重启，文件名编号（`_2`、`_3`）被重置，于是不同站点的
「通知公告」在入库时撞成了同一个名字。

后果有三层，一层比一层隐蔽：

1. 引用展示区分不开——用户看到三条「通知公告_tzgg.txt」，不知道哪条是他要的；
2. 时效折叠把它们当成「同一份通知的历年版本」，一篇留下、其余被当旧版丢掉；
3. 标题通道按「命中词数 → 文件名长度」排序时，这些泛标题会占据名额。

做法
----
不删任何数据。用**内容比对**反查每篇文档在语料清单里对应的 URL
（`docs.jsonl` 里有 url / title / file 三件套），再按
`栏目名_站点_短hash.txt` 重命名。

站点从 URL 取：主站取一级路径（`yjsy`、`wcyxyx` 这种），子站取子域名。
内容比对不上时退化为 `原名_来源_id.txt`，保证「至少能区分」。

用法
----
    python tools/rename_duplicate_docs.py            # 只打印计划，不改库
    python tools/rename_duplicate_docs.py --apply    # 真正执行
"""
from __future__ import annotations

import argparse
import difflib
import hashlib
import json
import os
import re
import subprocess
import sys
from collections import defaultdict
from urllib.parse import urlparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPUS = os.path.join(ROOT, "campus_data")
CONTAINER = "rag-postgres"
DB = "student_rag"

# 内容比对只看前 400 字：列表页开头就是栏目名和第一条标题，足够区分，又不会被长尾噪声干扰
SNIPPET = 400
MIN_RATIO = 0.60


def sql(query: str) -> list[list[str]]:
    out = subprocess.run(
        ["docker", "exec", CONTAINER, "psql", "-U", "postgres", "-d", DB, "-t", "-A", "-F", "\t", "-c", query],
        capture_output=True, text=True, encoding="utf-8",
    )
    if out.returncode != 0:
        raise SystemExit("SQL 失败：" + out.stderr[:400])
    return [line.split("\t") for line in out.stdout.split("\n") if line.strip()]


def sql_exec(query: str) -> None:
    out = subprocess.run(
        ["docker", "exec", CONTAINER, "psql", "-U", "postgres", "-d", DB, "-v", "ON_ERROR_STOP=1", "-c", query],
        capture_output=True, text=True, encoding="utf-8",
    )
    if out.returncode != 0:
        raise SystemExit("SQL 失败：" + out.stderr[:400])


def norm(text: str) -> str:
    """比对前抹掉空白和常见乱码差异，只留有意义的字"""
    text = re.sub(r"\s+", "", text or "")
    return text[:SNIPPET]


def load_manifest() -> list[dict]:
    """把所有抓取清单摊平成一张表：文件名 → (url, title, 本地路径)"""
    rows: list[dict] = []
    for dirpath, _, files in os.walk(CAMPUS):
        if "docs.jsonl" not in files:
            continue
        path = os.path.join(dirpath, "docs.jsonl")
        try:
            with open(path, encoding="utf-8") as handle:
                for line in handle:
                    line = line.strip()
                    if not line:
                        continue
                    try:
                        item = json.loads(line)
                    except json.JSONDecodeError:
                        continue
                    file_field = (item.get("file") or "").replace("\\", "/")
                    if not file_field:
                        continue
                    local = os.path.join(dirpath, file_field)
                    rows.append({
                        "stem": os.path.splitext(os.path.basename(file_field))[0],
                        "url": item.get("url") or "",
                        "title": item.get("title") or "",
                        "path": local,
                        "manifest": path,
                    })
        except OSError:
            continue
    return rows


def site_of(url: str) -> str:
    """站点标识：主站取一级路径，子站取子域名"""
    if not url:
        return "unknown"
    parsed = urlparse(url)
    host = parsed.netloc.split(":")[0]
    seg = [p for p in parsed.path.split("/") if p]
    if host.endswith("xync.edu.cn") and host.split(".")[0] == "www":
        return seg[0] if seg else "www"
    return host.split(".")[0] or "unknown"


def headline(text: str, limit: int = 22) -> str:
    """从正文里取第一句有意义的话当标题。

    附件类文档（`1.doc`、`3.xls`）在语料清单里登记的是下载时的真实文件名，
    靠「同名前缀」匹配不到；但它们的正文开头就是标题本身，
    如「附件1： 咸阳师范学院本科毕业论文（设计）课题申报表」，拿来用比补 id 清楚得多。
    """
    text = re.sub(r"\s+", " ", text or "").strip()
    if not text:
        return ""
    # 表格类 PDF 抽出来的字是「申 请 书」这种逐字带空格，先把汉字之间的单空格吃掉，
    # 否则文件名会被空格占满，真正的信息反而看不见
    text = re.sub(r"(?<=[\u4e00-\u9fa5])\s(?=[\u4e00-\u9fa5])", "", text)
    # 「附件1：」这类前缀保留——它们是用户辨认材料的线索
    return safe(re.split(r"[。；;]", text)[0], limit)


def safe(name: str, limit: int = 60) -> str:
    """文件名安全化：去掉路径分隔符与 Windows 非法字符"""
    name = re.sub(r'[\\/:*?"<>|\r\n\t]', "", name).strip(" .")
    return name[:limit] or "untitled"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apply", action="store_true", help="真正改库，不加只打印计划")
    args = parser.parse_args()

    print("[1/4] 找出同名组")
    groups = sql("""
        select filename from documents
        where deleted = 0 group by filename having count(*) > 1 order by count(*) desc
    """)
    names = [g[0] for g in groups]
    print(f"      {len(names)} 组")

    print("[2/4] 取出这些文档的正文")
    quoted = ",".join("'" + n.replace("'", "''") + "'" for n in names)
    rows = sql(f"""
        select d.id, d.filename, coalesce(d.source,'-'),
               replace(coalesce((select string_agg(c.content, '' order by c.id)
                         from document_chunks c where c.document_id = d.id), ''), chr(10), ' ')
        from documents d
        where d.deleted = 0 and d.filename in ({quoted})
        order by d.filename, d.id
    """)
    docs = [{"id": int(r[0]), "name": r[1], "source": r[2], "text": r[3] if len(r) > 3 else ""} for r in rows]
    print(f"      {len(docs)} 篇")

    print("[3/4] 按内容反查语料清单里的 URL")
    manifest = load_manifest()
    by_stem: dict[str, list[dict]] = defaultdict(list)
    for item in manifest:
        by_stem[item["stem"]].append(item)

    # 缓存文件正文，同一文件可能被多篇文档比对
    text_cache: dict[str, str] = {}

    def file_text(path: str) -> str:
        if path not in text_cache:
            try:
                with open(path, encoding="utf-8", errors="ignore") as handle:
                    text_cache[path] = handle.read()
            except OSError:
                text_cache[path] = ""
        return text_cache[path]

    plan: list[dict] = []
    used: set[str] = set()
    matched = 0
    for doc in docs:
        stem = os.path.splitext(doc["name"])[0]
        # 扩展名必须保留：把 `.doc` 改写成 `.txt` 会让人以为它是文本文件
        ext = os.path.splitext(doc["name"])[1]
        best, best_ratio = None, 0.0
        # 只和「同名前缀」的文件比：抓取器撞名时一定共用同一个栏目名
        for item in by_stem.get(stem, []) + [i for k, v in by_stem.items()
                                             if k.startswith(stem + "_") for i in v]:
            ratio = difflib.SequenceMatcher(None, norm(doc["text"]), norm(file_text(item["path"]))).ratio()
            if ratio > best_ratio:
                best, best_ratio = item, ratio
        if best and best_ratio >= MIN_RATIO:
            matched += 1
            site = site_of(best["url"])
            title = safe(best["title"] or stem, 40)
            tag = hashlib.md5(best["url"].encode("utf-8")).hexdigest()[:4]
            new = f"{title}_{site}_{tag}{ext}"
            reason = f"内容匹配 {best_ratio:.2f}  {best['url']}"
        else:
            # 附件类文档（1.doc / 3.xls）在清单里登记的是下载时的真实文件名，匹配不到；
            # 但它们的正文开头就是标题本身，拿来做名字比追加 id 有用得多
            head = headline(doc["text"])
            if head:
                new = f"{head}_{doc['id']}{ext}"
                reason = f"内容未匹配（最高 {best_ratio:.2f}），改用正文首句作标题"
            else:
                new = f"{safe(stem, 40)}_{safe(doc['source'], 10)}_{doc['id']}{ext}"
                reason = f"内容未匹配且无正文，退化为 id 后缀"
        # 同名冲突时补 id，保证全局唯一
        candidate, seq = new, 1
        while candidate in used:
            seq += 1
            base, ext = os.path.splitext(new)
            candidate = f"{base}_{seq}{ext}"
        used.add(candidate)
        plan.append({**doc, "new": candidate, "reason": reason})

    print(f"      内容匹配成功 {matched}/{len(docs)}")
    print("[4/4] 执行计划")
    for item in plan:
        flag = "" if item["new"] != item["name"] else "（不变）"
        print(f"  {item['id']:>6}  {item['name']}  ->  {item['new']} {flag}")
        print(f"           {item['reason']}")

    if not args.apply:
        print("\n未加 --apply，仅预览。确认无误后重跑：")
        print("  python tools/rename_duplicate_docs.py --apply")
        return 0

    changed = [p for p in plan if p["new"] != p["name"]]
    if not changed:
        print("没有需要改的")
        return 0
    statements = []
    for item in changed:
        old = item["name"].replace("'", "''")
        new = item["new"].replace("'", "''")
        statements.append(
            f"update documents set filename = '{new}' where id = {item['id']} and filename = '{old}';"
        )
    sql_exec("begin;" + "".join(statements) + "commit;")
    print(f"\n已重命名 {len(changed)} 篇")
    return 0


if __name__ == "__main__":
    sys.exit(main())
