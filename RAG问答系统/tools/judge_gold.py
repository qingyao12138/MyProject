# -*- coding: utf-8 -*-
"""判断 gold set 里的问题本身是否足以定位到唯一一份文件。

为什么要有这一步：
120 条 gold 里有相当一部分问句不带任何限定——「投标截止时间是什么时候？」
「推荐材料什么时候提交？」。学校语料里有几十份招标公告都写着投标截止时间，
可金标只认其中一份；这类样本无论怎么调检索都拿不到分，混在总数里会把真实进步压平。
要判断这一点，判据必须和检索结果无关，否则就是「检索没召回，所以问题不可判」的循环论证，
所以交给模型只读问题、不看检索结果做判断。

输出 tools/_gold_judge_<gold>.json：{qid: "SPECIFIC" | "GENERIC", ...}
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

OLLAMA = "http://127.0.0.1:11434/api/chat"
MODEL = "qwen2.5:7b"

PROMPT = """你是学校的行政办公室老师，每天要回答学生的问题。

下面是学生的一句话问题。请只根据这句话判断：不看任何上下文，你知不知道他问的是**哪一件具体的事**？

判断标准：
- 如果这句话里带了限定（某个项目名、某个部门、某个年份、某个具体场景），能对应到学校里的**一份**文件，
  回答 SPECIFIC。
- 如果这句话可以对应到学校里**很多份**不同的文件（比如「投标截止时间是什么时候」——每年几十个招标项目都有
  自己的截止时间；「申请材料有哪些」——几十个通知都列了材料），回答 GENERIC。
- 补充一条硬规则：如果整句话里没有任何具体限定（项目名、部门、年份、文号、专有名称），只剩下通用业务词
  （报名、流程、材料、时间、条件、要求），默认按 GENERIC 处理——学校每学期都会发一批同类通知。

只输出一个英文单词：SPECIFIC 或 GENERIC。不要解释。

学生的问题：%s"""


def ask(question, retries=2):
    payload = {
        "model": MODEL,
        "messages": [{"role": "user", "content": PROMPT % question}],
        "stream": False,
        "options": {"temperature": 0, "num_predict": 8},
    }
    for attempt in range(retries + 1):
        try:
            request = urllib.request.Request(
                OLLAMA, data=json.dumps(payload).encode("utf-8"), method="POST")
            request.add_header("Content-Type", "application/json")
            body = json.loads(urllib.request.urlopen(request, timeout=120).read())
            return body["message"]["content"]
        except Exception as exc:                     # noqa: BLE001
            if attempt == retries:
                sys.stderr.write("  调用失败 %s\n" % exc)
                return ""
    return ""


def parse(text):
    upper = (text or "").upper()
    if "GENERIC" in upper:
        return "GENERIC"
    if "SPECIFIC" in upper:
        return "SPECIFIC"
    return "UNKNOWN"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gold", default="tools/_gold_v4.jsonl")
    parser.add_argument("--tag", default="v4_tsv_clean", help="用于对照的评测 tag，只用于打印，不参与判断")
    args = parser.parse_args()

    rows = [json.loads(line) for line in open(args.gold, encoding="utf-8") if line.strip()]
    verdicts = {}
    for row in rows:
        verdicts[row["qid"]] = parse(ask(row["question"]))
        print("%-5s %-9s %s" % (row["qid"], verdicts[row["qid"]], row["question"]))

    generic = [q for q, v in verdicts.items() if v == "GENERIC"]
    unknown = [q for q, v in verdicts.items() if v == "UNKNOWN"]
    print("\nSPECIFIC %d / GENERIC %d / 未判出 %d（共 %d）"
          % (len(rows) - len(generic) - len(unknown), len(generic), len(unknown), len(rows)))

    out = "tools/_gold_judge_%s.json" % os.path.basename(args.gold).replace(".jsonl", "").lstrip("_")
    with open(out, "w", encoding="utf-8") as handle:
        json.dump(verdicts, handle, ensure_ascii=False, indent=1)
    print("→ %s" % out)


if __name__ == "__main__":
    main()
