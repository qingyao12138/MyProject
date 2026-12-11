"""回填 documents.source_url：官网文档的原始页面链接。

数据来源：campus_data 下每个采集目录的 docs.jsonl（爬虫落盘时记录的 file → url）。
按文件名精确匹配——文件名本身由「标题_文章ID.txt」构成，同一标题配同一文章 ID
在本库内是唯一的（重名文章靠 ID 区分），不需要模糊匹配。

实测覆盖 18,758 / 20,371（92.1%）：未命中的 1,613 篇里只有 31 篇是官网栏目页
（命名规则不同），其余全是人工上传的 pdf/xlsx 附件——它们本来就没有网页 URL，
source_url 保持为空，前端据此不渲染链接。

用法：
    python tools/backfill_source_url.py            # 预览（dry-run）
    python tools/backfill_source_url.py --apply    # 真正写库
"""
import argparse
import glob
import json
import os
import re
import subprocess
import sys

DEMO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPUS = os.path.join(DEMO, "campus_data")


def build_index():
    """扫描所有 docs.jsonl，得到 文件名 → URL。"""
    index = {}
    for path in glob.glob(os.path.join(CAMPUS, "**", "docs.jsonl"), recursive=True):
        with open(path, encoding="utf-8") as fh:
            for line in fh:
                try:
                    row = json.loads(line)
                except json.JSONDecodeError:
                    continue
                file = (row.get("file") or "").replace("\\", "/").rsplit("/", 1)[-1]
                if file and row.get("url"):
                    # 同名文件出现在多个采集批次时保留最后一次（更晚的批次内容更新）
                    index[file] = row["url"]
    return index


def load_filenames():
    """从库里拉全部未删除文档的文件名。走 docker exec psql，输出重定向为 UTF-8 字节。"""
    out = subprocess.run(
        ["docker", "exec", "rag-postgres", "psql", "-U", "postgres", "-d", "student_rag",
         "-t", "-A", "-c", "select id || '|' || filename from documents where deleted = 0"],
        capture_output=True)
    rows = out.stdout.decode("utf-8", errors="replace").splitlines()
    pairs = []
    for line in rows:
        line = line.strip()
        if "|" in line:
            doc_id, filename = line.split("|", 1)
            pairs.append((int(doc_id), filename))
    return pairs


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apply", action="store_true", help="真正执行 UPDATE；缺省只预览")
    args = parser.parse_args()

    index = build_index()
    print("docs.jsonl 索引 %d 条" % len(index))
    pairs = load_filenames()
    print("库内文档 %d 篇" % len(pairs))

    hit = miss = 0
    updates = []
    for doc_id, filename in pairs:
        url = index.get(filename)
        if url:
            hit += 1
            updates.append((doc_id, url))
        else:
            miss += 1
    print("可回填 %d（%.1f%%），无 URL %d" % (hit, 100.0 * hit / max(len(pairs), 1), miss))

    if not args.apply:
        print("\n-- 预览前 5 条：")
        for doc_id, url in updates[:5]:
            print("  %d -> %s" % (doc_id, url))
        print("加 --apply 真正写库")
        return

    # 分批 UPDATE，单条 SQL 里 CASE 拼接，避免 1.8 万条逐句执行
    batch = 500
    for start in range(0, len(updates), batch):
        chunk = updates[start:start + batch]
        rows = ",\n".join(
            "(%d::bigint, '%s'::varchar)" % (doc_id, url.replace("'", "''"))
            for doc_id, url in chunk)
        sql = ("UPDATE documents SET source_url = v.url, update_time = CURRENT_TIMESTAMP\n"
               "FROM (VALUES\n" + rows + "\n) AS v(id, url)\n"
               "WHERE documents.id = v.id AND documents.source_url IS DISTINCT FROM v.url;")
        proc = subprocess.run(["docker", "exec", "-i", "rag-postgres", "psql", "-U", "postgres",
                               "-d", "student_rag", "-v", "ON_ERROR_STOP=1"],
                              input=sql.encode("utf-8"), capture_output=True)
        if proc.returncode != 0:
            print("批次 %d 失败：%s" % (start // batch, proc.stderr.decode("utf-8", errors="replace")[:400]))
            sys.exit(1)
        print("  批次 %d：%d 条" % (start // batch + 1, len(chunk)))

    print("完成")


if __name__ == "__main__":
    main()
