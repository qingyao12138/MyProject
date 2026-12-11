# -*- coding: utf-8 -*-
"""
知识缺口盘点（P0 诊断工具，只读）

两路数据：
  需求侧 —— chat_history 里学生真实提过的问题，按主题统计提问次数与拒答次数
  供给侧 —— document_chunks 里该主题的语料命中块数

把两边放在一张表里，就能看出「问得多但库里少」的真缺口，
以及「问得多库里也多却仍拒答」的检索失效。

用法：python tools/gap_audit.py
输出：campus_data/10_覆盖率体检/缺口盘点.md
"""

import os
import subprocess
import json

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "campus_data", "10_覆盖率体检")
DB = "student_rag"

REFUSAL_RE = "(无法回答|未找到|没有找到|无法提供|资料不足|建议咨询|建议联系|暂无相关|未提及)"

# 主题 -> 检索用的同义词（任一字面命中即算该主题）
TOPICS = [
    ("奖学金",       ["奖学金"]),
    ("助学贷款",     ["助学贷款", "生源地贷款", "国家助学"]),
    ("助学金/困难认定", ["助学金", "家庭经济困难", "困难认定", "贫困生"]),
    ("校园卡/一卡通", ["校园卡", "一卡通"]),
    ("补考/重修",    ["补考", "重修", "清考"]),
    ("成绩/绩点",    ["成绩", "绩点", "学分"]),
    ("转专业",       ["转专业"]),
    ("学籍/证明",    ["学籍", "在读证明", "学生证"]),
    ("毕业/学位",    ["毕业", "学位", "毕业论文"]),
    ("实习/就业",    ["实习", "就业", "三方协议", "招聘"]),
    ("档案/户口",    ["档案", "户口", "户籍"]),
    ("宿舍/后勤",    ["宿舍", "公寓", "报修"]),
    ("食堂",         ["食堂"]),
    ("图书/借阅",    ["图书馆", "借书", "借阅"]),
    ("医保/体检",    ["医保", "医疗", "体检"]),
    ("入党/评优",    ["入党", "党员", "评优", "三好学生"]),
    ("缴费/收费",    ["缴费", "学费", "住宿费", "收费标准"]),
    ("报到证/派遣",  ["报到证", "派遣"]),
    ("考试/四六级",  ["四六级", "英语等级", "期末考试"]),
    ("考研/推免",    ["考研", "推免", "保研"]),
]


def sql(query):
    """执行 SQL，返回行列表（每行为字段列表）"""
    cmd = ["docker", "exec", "rag-postgres", "psql", "-U", "postgres",
           "-d", DB, "-t", "-A", "-F", "\x1f", "-c", query]
    p = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="ignore")
    if p.returncode != 0:
        raise RuntimeError(p.stderr[:400])
    rows = []
    for line in p.stdout.splitlines():
        line = line.strip()
        if line:
            rows.append(line.split("\x1f"))
    return rows


def main():
    os.makedirs(OUT_DIR, exist_ok=True)

    total_row = sql("SELECT count(*), count(DISTINCT user_id), count(DISTINCT session_id) "
                    "FROM chat_history;")[0]
    total, users, sessions = int(total_row[0]), int(total_row[1]), int(total_row[2])

    base_row = sql("SELECT count(*) FILTER (WHERE answer ~ '%s'), "
                   "count(*) FILTER (WHERE sources IS NULL OR sources='' OR sources='[]') "
                   "FROM chat_history;" % REFUSAL_RE)[0]
    refused, nosrc = int(base_row[0]), int(base_row[1])

    doc_row = sql("SELECT count(*) FROM documents WHERE deleted=0 AND status=1;")[0]
    chunk_row = sql("SELECT count(*) FROM document_chunks;")[0]

    # 需求侧
    demand = {}
    for name, kws in TOPICS:
        cond = " OR ".join("question LIKE '%%%s%%'" % k for k in kws)
        r = sql("SELECT count(*), count(*) FILTER (WHERE answer ~ '%s') "
                "FROM chat_history WHERE %s;" % (REFUSAL_RE, cond))[0]
        demand[name] = (int(r[0]), int(r[1]))

    # 供给侧
    supply = {}
    for name, kws in TOPICS:
        cond = " OR ".join("content LIKE '%%%s%%'" % k for k in kws)
        r = sql("SELECT count(*) FROM document_chunks WHERE %s;" % cond)[0]
        supply[name] = int(r[0])

    # 拒答问题原文（去重）
    refuse_rows = sql(
        "SELECT count(*) AS c, left(question,50) FROM chat_history "
        "WHERE answer ~ '%s' GROUP BY left(question,50) ORDER BY 1 DESC LIMIT 30;" % REFUSAL_RE)

    lines = []
    A = lines.append
    A("# 知识缺口盘点（P0 诊断）")
    A("")
    A("> 生成方式：`tools/gap_audit.py`（只读，不改任何数据）")
    A("")
    A("## 一、数据概况")
    A("")
    A("| 指标 | 数值 |")
    A("|---|---:|")
    A("| 问答记录 | %d 轮 |" % total)
    A("| 会话数 | %d |" % sessions)
    A("| 提问用户数 | %d |" % users)
    A("| 疑似拒答 | %d（%.1f%%） |" % (refused, 100.0 * refused / total if total else 0))
    A("| 无来源答案 | %d |" % nosrc)
    A("| 已审核文档 | %s 篇 |" % doc_row[0])
    A("| 分块总数 | %s |" % chunk_row[0])
    A("")
    A("## 二、需求 vs 供给矩阵")
    A("")
    A("「提问数」= 学生问过多少次；「拒答」= 其中答不上来的次数；")
    A("「语料块」= 知识库里包含该主题的分块数量。")
    A("")
    A("| 主题 | 提问数 | 其中拒答 | 语料块 | 判断 |")
    A("|---|---:|---:|---:|---|")
    for name, _ in TOPICS:
        q, r = demand[name]
        s = supply[name]
        if q == 0 and s == 0:
            continue
        if q == 0:
            verdict = "语料有、无人问"
        elif s == 0:
            verdict = "**真缺口：有人问、库里零**"
        elif r > 0 and r >= q * 0.5:
            verdict = "**高热拒答：有语料仍答不上→查检索**"
        elif r > 0:
            verdict = "部分拒答"
        elif s < 20:
            verdict = "语料偏薄"
        else:
            verdict = "正常"
        A("| %s | %d | %d | %d | %s |" % (name, q, r, s, verdict))
    A("")
    A("## 三、拒答问题清单（Top 30）")
    A("")
    A("| 次数 | 问题 |")
    A("|---:|---|")
    for c, q in refuse_rows:
        A("| %s | %s |" % (c, q.replace("|", "\\|")))
    A("")
    A("## 四、结论")
    A("")
    A("- 拒答率 %.1f%%，其中约 %.0f%% 集中在少数几个主题上。" % (
        100.0 * refused / total if total else 0,
        100.0 * sum(c for c, _ in [(int(x[0]), x[1]) for x in refuse_rows[:3]]) / refused if refused else 0))
    A("- 「食堂」「研究生宿舍」这类属于学校不公开的信息，拒答是**正确行为**，不是缺口。")
    A("- 真正需要判断的是：语料块 > 0 但拒答次数也高的主题——那是检索问题，不是爬取问题。")
    A("")

    out = os.path.join(OUT_DIR, "缺口盘点.md")
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    print("\n".join(lines[:60]))
    print("\n已写入", out)


if __name__ == "__main__":
    main()
