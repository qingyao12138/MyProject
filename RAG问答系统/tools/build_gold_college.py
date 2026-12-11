"""
生成「学院名录类问题」金标集（tools/_gold_college.jsonl）。

为什么单独建一份：现有的 _gold_v5.jsonl 是从教务处/主站的问答里挑的，
一条「XX 学院有哪些专业」都没有。而 P1-2 补抓的 88 篇学院页面里，
专业介绍、学院简介、组织机构这类「名录页」占了绝大多数——
它们的共同特点是**正文里从不出现自己的标题**（《城市管理专业介绍》正文
从「培养目标：本专业培养……」开始），向量和关键词两路都召不回来。
不单独造一份金标，这类问题改好改坏都看不出来。

金标允许多份备选（alt）：学院常把一个专业的介绍拆成若干独立页面，
问到「有哪些专业」时命中其中任意一页都算召回成功，只认一页会把正确答案判成 MISS。

用法：
    python tools/build_gold_college.py
"""
import json
import re
import subprocess
import sys

DB = "student_rag"

# （问题编号，问题，首选金标文件名，其余同样算对的文件名）
CASES = [
    ("C01", "计算机学院有哪些专业？",
     "计算机学院_专业介绍_0c946c14.txt", []),
    ("C02", "物理与电子工程学院开设了哪些专业？",
     "物理与电子工程学院_物理与电子工程学院专业设置简介_18f5cf11.txt", []),
    ("C03", "教育科学学院有哪些专业？",
     "教育科学学院_专业设置_176e04fe.txt", []),
    ("C04", "马克思主义学院开设了哪些专业？",
     "马克思主义学院_城市管理专业介绍（非师范类）_6eda071d.txt",
     ["马克思主义学院_公共事业管理专业介绍（非师范类）_febe4a6d.txt",
      "马克思主义学院_思想政治教育专业介绍（师范类）_cb67de8a.txt",
      "马克思主义学院_社会工作专业介绍（非师范类）_742839e2.txt"]),
    ("C05", "体育学院简介", "体育学院_学院简介_4620b6ba.txt", []),
    ("C06", "设计学院的党政领导是谁？", "设计学院_党政领导_533bbab8.txt", []),
    ("C07", "音乐学院现任领导是谁？", "音乐学院_现任领导_1cb623fb.txt", []),
    ("C08", "计算机学院的机构设置", "计算机学院_机构设置_a7ed4bcc.txt", []),
    ("C09", "地理与环境学院的组织机构",
     "地理与环境学院_组织机构_6fe0eefa.txt", ["地理与环境学院_组织机构_ef863e98.txt"]),
    ("C10", "于右任书法学院简介", "于右任书法学院_于右任书法学院_a66324fc.txt", []),
    ("C11", "秦都书院简介",
     "秦都书院_学院简介_d71bd09a.txt", ["秦都书院_学院概况_3e013dbb.txt"]),
    ("C12", "计算机学院人工智能专业介绍", "计算机学院_人工智能专业_3da4bb7b.txt", []),
    ("C13", "电气工程及其自动化专业介绍",
     "物理与电子工程学院_电气工程及其自动化专业简介（本科）_e8a3086a.txt", []),
    ("C14", "马克思主义学院学院简介", "马克思主义学院_学院简介_35cfd0e2.txt", []),
    ("C15", "美术学院的组织机构", "美术学院_组织机构_c8e84f8e.txt", []),
]

SUFFIX = (".htm.txt", ".html.txt", ".txt", ".docx", ".doc", ".pdf", ".xlsx", ".xls")
NOISE = re.compile("转发教务处|转发|教务处|关于|开展|上半年|下半年|春季|秋季"
                   "|第[一二三四五六七八九十\\d]+批|工作|的|的?通知|报名")
PUNCT = re.compile(r"[^\u4e00-\u9fa5a-zA-Z0-9]")


def title_key(name):
    """与 eval_retrieval.py / TemporalRanker 完全一致的归一化，改一处要同步三处"""
    text = name or ""
    lowered = text.lower()
    for suffix in SUFFIX:
        if lowered.endswith(suffix):
            text = text[: -len(suffix)]
            break
    text = re.sub(r"_\d+$", "", text)
    text = re.sub(r"20\d{2}年?", "", text)
    text = NOISE.sub("", text)
    return PUNCT.sub("", text)


def lookup(names):
    """按文件名回查文档 id 与正文开头，顺手确认金标确实在库里"""
    quoted = ",".join("'%s'" % name.replace("'", "''") for name in names)
    sql = ("select id, filename from documents where status = 1 and deleted = 0 "
           "and filename in (%s)" % quoted)
    out = subprocess.run(
        ["docker", "exec", "rag-postgres", "psql", "-U", "postgres", "-d", DB,
         "-t", "-A", "-F", "|", "-c", sql],
        capture_output=True, text=True, encoding="utf-8")
    if out.returncode != 0:
        print(out.stderr)
        sys.exit(1)
    found = {}
    for line in out.stdout.strip().split("\n"):
        if "|" in line:
            doc_id, filename = line.split("|", 1)
            found[filename] = int(doc_id)
    return found


def main():
    all_names = [name for _, _, name, alts in CASES for name in [name] + alts]
    found = lookup(all_names)

    rows = []
    missing = []
    for qid, question, name, alts in CASES:
        if name not in found:
            missing.append(name)
            continue
        usable_alts = [alt for alt in alts if alt in found]
        rows.append({
            "qid": qid,
            "question": question,
            "doc_id": found[name],
            "doc_name": name,
            "title_key": title_key(name),
            "alt_names": usable_alts,
            "alt_title_keys": [title_key(alt) for alt in usable_alts],
        })

    with open("tools/_gold_college.jsonl", "w", encoding="utf-8") as handle:
        for row in rows:
            handle.write(json.dumps(row, ensure_ascii=False) + "\n")

    print("写入 %d 条金标 -> tools/_gold_college.jsonl" % len(rows))
    if missing:
        print("库里找不到（已跳过）：")
        for name in missing:
            print("   ", name)


if __name__ == "__main__":
    main()
