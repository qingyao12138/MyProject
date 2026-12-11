"""语义级评测：判断检索返回的资料里到底有没有能回答问题的内容。

为什么还要这一个脚本：
    eval_retrieval.py 用「返回的文档标题是否与 gold 同标题」判命中，
    这对校园办事问答并不成立——「获取招标文件的时间是什么时候」在库里有几十份
    招标公告都能回答，绑定其中一份做 gold，系统返回另一份就是「错」，
    但用户其实拿到了正确答案。

    真正的判据是「这段资料能不能回答问题」，只能让模型读一遍。
    代价是每条要一次模型调用，所以只在本机跑、只做抽样评测。

用法：
    python tools/eval_answerable.py --gold tools/_gold_v2.jsonl --tag g2
"""

import argparse
import json
import re
import statistics
import urllib.request

BASE = "http://127.0.0.1:8080"
OLLAMA = "http://127.0.0.1:11434"
MODEL = "qwen2.5:7b"

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

PROMPT = """下面是一个学生的问题，和检索系统返回的三段资料。请判断这些资料里有没有能**直接回答**问题的内容。

判断标准：
- 「能回答」指资料里明确写了答案（数字、条件、地点、流程、时间等），学生看完就能照做；
- 只是提到相关主题、但没给出答案的，算「不能回答」；
- 讲的是同类事项、但不是问题所指的那一件的，算「不能回答」
  （例如问某个项目的截止时间，资料写的是另一个项目的时间）。

问题：%s

资料1：%s

资料2：%s

资料3：%s

只输出两行，不要任何多余文字：
第一行：ANSWERABLE=<0/1/2/3>  能回答时填资料序号，都不能回答填 0
第二行：REASON=<不超过 30 字>"""


def post(url, payload, token=None, timeout=300):
    request = urllib.request.Request(url, data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8"))


def judge(question, contents):
    while len(contents) < 3:
        contents.append("（无）")
    prompt = PROMPT % (question,
                       contents[0][:700], contents[1][:700], contents[2][:700])
    body = post(OLLAMA + "/api/generate",
                {"model": MODEL, "prompt": prompt, "stream": False,
                 "options": {"temperature": 0, "num_predict": 80}})
    text = body.get("response", "")
    matched = re.search(r"ANSWERABLE\s*=\s*([0-3])", text)
    index = int(matched.group(1)) if matched else -1
    reason = ""
    matched_reason = re.search(r"REASON\s*=\s*(.+)", text)
    if matched_reason:
        reason = matched_reason.group(1).strip()[:40]
    return index, reason


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gold", default="tools/_gold_v2.jsonl")
    parser.add_argument("--tag", default="ans")
    parser.add_argument("--limit", type=int, default=0)
    args = parser.parse_args()

    with open(args.gold, encoding="utf-8") as handle:
        gold = [json.loads(line) for line in handle if line.strip()]
    if args.limit:
        gold = gold[:args.limit]

    token = post(BASE + "/api/auth/login",
                 {"username": "admin", "password": "123456"})["data"]["token"]
    # 清一次查询缓存，保证这一轮拿到的是真实检索结果而不是上一次的复用
    post(BASE + "/api/knowledge/cache/clear", {}, token)

    rows = []
    for item in gold:
        data = post(BASE + "/api/chat/ask",
                    {"question": item["question"], "sessionId": "ans-%s" % item["qid"]},
                    token)["data"]
        sources = (data.get("sources") or [])[:3]
        contents = [s.get("content") or "" for s in sources]
        index, reason = judge(item["question"], contents)

        rows.append({
            "qid": item["qid"],
            "question": item["question"],
            "gold": item["doc_name"],
            "answerable_at": index,
            "reason": reason,
            "sources": [s.get("documentName") for s in sources],
            "refused": data.get("refused"),
            "cost_ms": data.get("retrieveCostMs"),
        })
        mark = "可答(资料%d)" % index if index > 0 else ("不可答" if index == 0 else "解析失败")
        print("%-4s %-30s %s" % (item["qid"], item["question"][:30], mark))
        if index == 0:
            print("      理由：%s" % reason)

    total = len(rows)
    ok = sum(1 for row in rows if row["answerable_at"] > 0)
    failed = sum(1 for row in rows if row["answerable_at"] < 0)
    print("\n" + "=" * 56)
    print("Answerable@3 %d/%d = %.1f%%（解析失败 %d 条）" % (
        ok, total, ok * 100.0 / max(total, 1), failed))
    if rows:
        costs = [row["cost_ms"] for row in rows if row["cost_ms"]]
        if costs:
            print("平均检索 %d ms" % statistics.mean(costs))

    out = "tools/_ans_%s.json" % args.tag
    with open(out, "w", encoding="utf-8") as handle:
        json.dump(rows, handle, ensure_ascii=False, indent=2)
    print("结果已写入 %s" % out)


if __name__ == "__main__":
    main()
