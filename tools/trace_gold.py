"""对 gold set 逐条做链路追踪，定位目标文档死在检索的哪一步。

用法：
    python tools/trace_gold.py                 # 只追评测里未命中的
    python tools/trace_gold.py --all           # 全部追一遍
    python tools/trace_gold.py --qids G001,G005
"""

import argparse
import json
import os
import re
import statistics
import urllib.request

BASE = "http://127.0.0.1:8080"
# 本机开着 HTTP_PROXY 时，127.0.0.1 也会被送进代理，直接 502
urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

# 与 eval_retrieval.py / build_gold.py / TemporalRanker 保持同一套归一化规则
TITLE_NOISE = re.compile(
    "转发教务处|转发|教务处|关于|开展|上半年|下半年|春季|秋季"
    "|第[一二三四五六七八九十\\d]+批|工作|的|的?通知|报名"
)
PUNCT = re.compile(r"[^\u4e00-\u9fa5a-zA-Z0-9]")
SUFFIX = (".htm.txt", ".html.txt", ".txt", ".docx", ".doc", ".pdf", ".xlsx", ".xls")


def title_key(name):
    text = name or ""
    lowered = text.lower()
    for suffix in SUFFIX:
        if lowered.endswith(suffix):
            text = text[: -len(suffix)]
            break
    text = re.sub(r"_\d+$", "", text)
    text = re.sub(r"20\d{2}年?", "", text)
    text = TITLE_NOISE.sub("", text)
    return PUNCT.sub("", text)


def lcs(a, b):
    prev = [0] * (len(b) + 1)
    for i in range(1, len(a) + 1):
        curr = [0] * (len(b) + 1)
        for j in range(1, len(b) + 1):
            curr[j] = prev[j - 1] + 1 if a[i - 1] == b[j - 1] else max(prev[j], curr[j - 1])
        prev = curr
    return prev[len(b)]


def same_family(a, b):
    if not a or not b:
        return False
    return lcs(a, b) / min(len(a), len(b)) >= 0.8


def post(path, payload, token=None, timeout=300):
    request = urllib.request.Request(
        BASE + path, data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8"))


def load_gold(path):
    with open(path, encoding="utf-8") as handle:
        return {row["qid"]: row for row in (json.loads(line) for line in handle if line.strip())}


def stage_line(stage):
    if not stage["present"]:
        return "  %-16s size=%-3d  ✗ 不在本阶段" % (stage["stage"], stage["size"])
    return "  %-16s size=%-3d  第 %-2d 名（本阶段占 %d 条）" % (
        stage["stage"], stage["size"], stage["rank"], stage["blocks"])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gold", default="tools/_gold_set.jsonl")
    parser.add_argument("--eval", default="tools/_eval_v1.json")
    parser.add_argument("--tag", default="trace1")
    parser.add_argument("--qids", default=None)
    parser.add_argument("--all", action="store_true")
    args = parser.parse_args()

    gold = load_gold(args.gold)
    if args.qids:
        wanted = [qid.strip() for qid in args.qids.split(",") if qid.strip()]
    elif args.all or not os.path.exists(args.eval):
        wanted = list(gold.keys())
    else:
        with open(args.eval, encoding="utf-8") as handle:
            detail = json.load(handle)["details"]
        wanted = [row["qid"] for row in detail if not row["rank"]]

    token = post("/api/auth/login", {"username": "admin", "password": "123456"})["data"]["token"]

    rows = []
    for qid in wanted:
        item = gold.get(qid)
        if not item:
            continue
        body = post("/api/knowledge/trace",
                    {"question": item["question"], "docId": item["doc_id"]}, token)["data"]
        stages = body["stages"]

        # 注意不能用「第一个不在的阶段」判断：关键词召回没有命中很常见，
        # 而向量通道已经把它带进池子了，后面几个阶段照样存在。
        # 真正的位置是「最后仍存在的阶段」的下一个阶段。
        last_present = None
        for index, stage in enumerate(stages):
            if stage["present"]:
                last_present = index
        if last_present is None:
            lost_at = "未进入召回"
        elif last_present + 1 < len(stages):
            lost_at = stages[last_present + 1]["stage"]
        else:
            lost_at = None

        print("%s %s" % (qid, item["question"]))
        print("   gold %s  %s" % (item["doc_id"], item["doc_name"][:52]))
        for stage in stages:
            print(stage_line(stage))
        for note in body.get("notes") or []:
            print("   · %s" % note)
        if lost_at == "未进入召回":
            print("   → 向量与关键词都没召回，属于检索能力问题")
        elif lost_at:
            print("   → 精确文档消失于：%s" % lost_at)
        else:
            print("   → 全程存在")

        # 最终判定与评测同一口径：同标题的副本或更新版本也算命中。
        # 只看 docId 会把「系统返回了同一份通知的另一个副本」误判成丢失——
        # 库里 44% 的文档本身就有重名副本，实践中精确 id 消失不等于用户没拿到答案。
        gold_key = title_key(item["doc_name"])
        exact = next((row for row in body["final"] if row["documentId"] == item["doc_id"]), None)
        family = next((row for row in body["final"]
                       if same_family(gold_key, title_key(row["documentName"] or ""))), None)
        if exact:
            verdict = "命中（同一文档）第 %d 名" % exact["rank"]
        elif family:
            verdict = "命中（同标题副本）第 %d 名" % family["rank"]
        else:
            verdict = "未命中"
        print("   → 最终：%s" % verdict)
        print("   final: " + " | ".join(
            "%s(%s)" % ((row["documentName"] or "")[:26], row["documentId"])
            for row in body["final"]))
        print()

        rows.append({
            "qid": qid,
            "question": item["question"],
            "doc_id": item["doc_id"],
            "doc_name": item["doc_name"],
            "lost_at": lost_at,
            "verdict": verdict,
            "hit": bool(exact or family),
            "notes": body.get("notes") or [],
            "stages": stages,
            "final": body["final"],
            "cost_ms": body["costMs"],
        })

    if rows:
        print("=" * 60)
        hit = sum(1 for row in rows if row["hit"])
        print("最终命中 %d/%d（含同标题副本）" % (hit, len(rows)))

        # 只对「最终没拿到答案」的那部分统计丢失阶段，否则会被正确替换的样本稀释
        miss = [row for row in rows if not row["hit"]]
        if miss:
            counter = {}
            for row in miss:
                key = row["lost_at"] or "进了最终结果但被判不相关"
                counter[key] = counter.get(key, 0) + 1
            print("\n未命中样本的丢失阶段（%d 条）：" % len(miss))
            for key, value in sorted(counter.items(), key=lambda kv: -kv[1]):
                print("  %-24s %d 条" % (key, value))
        print("\n平均耗时 %d ms" % statistics.mean(row["cost_ms"] for row in rows))

    out = "tools/_trace_%s.json" % args.tag
    with open(out, "w", encoding="utf-8") as handle:
        json.dump(rows, handle, ensure_ascii=False, indent=2)
    print("\n结果已写入 %s" % out)


if __name__ == "__main__":
    main()
