# -*- coding: utf-8 -*-
"""对未命中的评测样本做「这个金标到底可不可判」的检查。

思路：把问题切成两字窗口当作词，分别统计这些词在 gold 与 top1 正文里的覆盖率。
如果 top1 的覆盖率不比 gold 低，说明换一个同样合理的文档也能回答这句话，
问题本身缺了「指的是哪一份」的限定——这类样本再调检索也调不动。
"""
import json
import os
import re
import subprocess
import sys


def psql(sql):
    # Windows 下 psql 按本地代码页解释 stdin，中文文件名会静默匹配不上，必须显式声明 UTF8
    env = dict(os.environ)
    env["PGCLIENTENCODING"] = "UTF8"
    out = subprocess.run(
        ["docker", "exec", "-i", "rag-postgres", "psql", "-U", "postgres", "-d", "student_rag",
         "-t", "-A", "-F", "\t", "-v", "ON_ERROR_STOP=1"],
        input=sql.encode("utf-8"), capture_output=True, env=env)
    text = out.stdout.decode("utf-8", "replace")
    if out.returncode != 0:
        sys.stderr.write(out.stderr.decode("utf-8", "replace")[:400])
    return text


def grams(text, k=2):
    """连续汉字/字母数字串上取 k 字窗口，去掉纯标点"""
    words = set()
    for run in re.findall(r"[\u4e00-\u9fa5A-Za-z0-9]+", text or ""):
        if len(run) <= k:
            words.add(run)
            continue
        for i in range(len(run) - k + 1):
            words.add(run[i:i + k])
    return words


def main():
    tag = sys.argv[1] if len(sys.argv) > 1 else "v4_tsv_clean"
    limit = int(sys.argv[2]) if len(sys.argv) > 2 else 12
    data = json.load(open("tools/_eval_%s.json" % tag, encoding="utf-8"))
    miss = [row for row in data["details"] if not row["rank"]][:limit]

    names = set()
    for row in miss:
        names.add(row["gold"])
        names.update(row["top"][:1])
    literal = ",".join("'" + n.replace("'", "''") + "'" for n in names if n)
    # 正文里有换行和制表符，直接 string_agg 会把按行解析的输出撕碎，先压成单行
    sql = """
select d.filename,
       regexp_replace(left(string_agg(c.content, ' ' order by c.id), 60000), '[\\r\\n\\t]+', ' ', 'g')
from documents d join document_chunks c on c.document_id = d.id
where d.filename in (%s) and d.deleted = 0
group by d.filename;
""" % literal
    content = {}
    for line in psql(sql).splitlines():
        if "\t" not in line:
            continue
        name, body = line.split("\t", 1)
        content[name] = body
    missing = [n for n in names if n and n not in content]
    if missing:
        print("正文没取到的文档 %d 个，例如 %s" % (len(missing), missing[0][:40]))

    print("%-5s %-4s %-5s %-5s  %s" % ("qid", "gold", "top1", "判定", "问题"))
    ambiguous = 0
    for row in miss:
        terms = grams(row["question"])
        gold = content.get(row["gold"], "")
        top1 = content.get(row["top"][0], "") if row["top"] else ""
        cov_gold = len([t for t in terms if t in gold]) / max(len(terms), 1)
        cov_top1 = len([t for t in terms if t in top1]) / max(len(terms), 1)
        verdict = "不可判" if cov_top1 >= cov_gold - 0.05 else "真错"
        if verdict == "不可判":
            ambiguous += 1
        print("%-5s %-4.2f %-5.2f %-5s  %s" % (row["qid"], cov_gold, cov_top1, verdict, row["question"]))
        print("      gold %s" % row["gold"][:60])
        print("      top1 %s" % (row["top"][0][:60] if row["top"] else "-"))

    print("\n抽样 %d 条：%d 条 top1 覆盖率不低于 gold（问题本身没有区分度），%d 条 gold 更贴合"
          % (len(miss), ambiguous, len(miss) - ambiguous))


if __name__ == "__main__":
    main()
