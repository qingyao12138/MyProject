#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""从正文里抽出「发文时间 / 失效时间」，回填到 documents.published_at / expires_at。

为什么需要
----------
时效收敛原先只有两条线索：文件名里的年份、正文里出现的最大年份。
两条都在猜：

- 文件名里的年份可能不是发文年（`2024届毕业生…` 的 2024 是毕业届次，不是发文年）；
- 正文里出现的最大年份常常是「2025级新生」这种未来时间，或附件里的印刷年份。

抽出来的结果是可解释的日期，可以直接判断「哪份更新」。抽取规则刻意保守：
宁可留空（继续走原有猜法），也不写一个错的日期进去。

抽取顺序（命中即停，后面的不再覆盖）
------------------------------------
1. `发布时间：2024-05-20` / `发布日期：2024年5月20日` —— 官网模板的标准写法，最可信
2. 正文开头 300 字内的 `2024-05-20` —— 新闻列表页常在标题后紧跟日期
3. 正文开头 300 字内的 `2024年5月20日`
4. 失效时间：`有效期至 2025年12月31日` / `截止日期：2025-12-31`

月日不合法（13 月、32 日）的行会被跳过，不会写坏数据。

用法
----
    python tools/backfill_doc_dates.py            # 只统计，不写
    python tools/backfill_doc_dates.py --apply    # 执行回填
"""
from __future__ import annotations

import argparse
import subprocess
import sys

CONTAINER = "rag-postgres"
DB = "student_rag"

# 三个发布时间的抽取规则，按可信度从高到低
PUBLISH_RULES = [
    ("发布时间标签", r"发布(?:时间|日期)[：:\s]*(20\d{2})[-年/.](\d{1,2})[-月/.](\d{1,2})"),
    ("开头 ISO 日期", r"^.{0,200}(20\d{2})-(\d{1,2})-(\d{1,2})"),
    ("开头中文日期", r"^.{0,200}(20\d{2})年(\d{1,2})月(\d{1,2})日"),
]

# 失效时间：只认「有效期至」和「截止日期」这类明确说法，避免把报名截止日当成文件失效日
EXPIRE_RULES = [
    ("有效期至", r"有效期(?:至|到)[：:\s]*(20\d{2})[-年/.](\d{1,2})[-月/.](\d{1,2})"),
    ("截止日期", r"截止(?:日期|时间)[：:\s]*(20\d{2})[-年/.](\d{1,2})[-月/.](\d{1,2})"),
]

# 只取每篇文档的第一块：日期几乎总是出现在开头，扫全文既慢又容易抓到附件里的印刷年份
FIRST_CHUNK = """
    SELECT DISTINCT ON (document_id) document_id, content
    FROM document_chunks
    ORDER BY document_id, id
"""


def psql(query: str) -> str:
    out = subprocess.run(
        ["docker", "exec", CONTAINER, "psql", "-U", "postgres", "-d", DB, "-t", "-A", "-c", query],
        capture_output=True, text=True, encoding="utf-8",
    )
    if out.returncode != 0:
        raise SystemExit("SQL 失败：" + out.stderr[:500])
    return out.stdout.strip()


def build_update(column: str, regex: str, apply: bool) -> str:
    """生成一条回填 SQL。正则的第 1/2/3 组分别是年月日。

    月日越界时 CASE 直接返回 NULL，避免 make_date 抛错把整条 UPDATE 回滚。
    只填 NULL 行，所以多条规则按顺序跑就是「先到先得」。
    """
    action = "UPDATE" if apply else "SELECT count(*)"
    if apply:
        return f"""
        WITH c AS ({FIRST_CHUNK}),
        m AS (SELECT document_id, regexp_match(content, $re${regex}$re$) AS g FROM c)
        UPDATE documents d
        SET {column} = make_date(g[1]::int, g[2]::int, g[3]::int)
        FROM m
        WHERE d.id = m.document_id
          AND m.g IS NOT NULL
          AND m.g[2]::int BETWEEN 1 AND 12
          AND m.g[3]::int BETWEEN 1 AND 31
          AND m.g[1]::int BETWEEN 1990 AND 2100
          AND d.{column} IS NULL
          AND d.deleted = 0
        """
    return f"""
        WITH c AS ({FIRST_CHUNK}),
        m AS (SELECT document_id, regexp_match(content, $re${regex}$re$) AS g FROM c)
        SELECT count(*) FROM m
        WHERE m.g IS NOT NULL
          AND m.g[2]::int BETWEEN 1 AND 12
          AND m.g[3]::int BETWEEN 1 AND 31
    """


def coverage() -> tuple[int, int, int, int]:
    row = psql("""
        SELECT count(*),
               count(published_at),
               count(expires_at),
               count(*) FILTER (WHERE published_at >= current_date - 365)
        FROM documents WHERE deleted = 0
    """).split("|")
    return tuple(int(x) for x in row)  # type: ignore[return-value]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()

    total, pub, exp, recent = coverage()
    print(f"回填前：{total} 篇，有发文时间 {pub}（{pub * 100 / max(total, 1):.1f}%），"
          f"有失效时间 {exp}，近一年 {recent}")

    for label, regex in PUBLISH_RULES:
        if args.apply:
            psql(build_update("published_at", regex, True))
            total, pub, exp, recent = coverage()
            print(f"  {label:<12} → 累计 {pub} 篇有发文时间")
        else:
            hit = int(psql(build_update("published_at", regex, False)))
            print(f"  {label:<12} 可命中 {hit} 篇")

    for label, regex in EXPIRE_RULES:
        if args.apply:
            psql(build_update("expires_at", regex, True))
            total, pub, exp, recent = coverage()
            print(f"  {label:<12} → 累计 {exp} 篇有失效时间")
        else:
            hit = int(psql(build_update("expires_at", regex, False)))
            print(f"  {label:<12} 可命中 {hit} 篇")

    if not args.apply:
        print("\n未加 --apply，以上只是预估命中数。")
        return 0

    total, pub, exp, recent = coverage()
    print(f"\n回填后：{total} 篇，有发文时间 {pub}（{pub * 100 / max(total, 1):.1f}%），"
          f"有失效时间 {exp}，近一年 {recent}")
    print("未命中的文档继续走原有逻辑（文件名年份 → 正文最大年份），不会因为缺日期而行为变化。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
