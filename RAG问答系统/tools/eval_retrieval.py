"""
检索质量评测：Hit@K / MRR / 多样性 / 耗时。

和已有的 rag_eval.py 的区别：那个测的是「答案里有没有出现 8000」这种关键词，
只能发现问题，无法判断是检索没找对还是生成没答好。这里测的是**检索有没有把
正确文档排进前 K**，指标和生成质量解耦。

匹配用归一化标题（TemporalRanker.titleKey）而不是 documentId：
同一份《学籍管理规定》在库里有多份抓取副本，命中任一副本对用户来说都是答对了。

用法：
    python tools/eval_retrieval.py                  # 跑一遍，打印报告
    python tools/eval_retrieval.py --tag baseline   # 结果存 tools/_eval_<tag>.json
    python tools/eval_retrieval.py --mode hybrid    # 指定检索模式做消融
"""

import argparse
import json
import re
import statistics
import time
import urllib.request

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

BASE = "http://127.0.0.1:8080"

# 与 build_gold.py / TemporalRanker 保持同一套归一化规则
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
    """
    两个标题是否属于同一族。

    不能用精确相等：gold 是「关于做好2017年6月全国大学英语四、六级考试报名工作的通知」，
    系统返回的是「关于做好2026年上半年全国大学英语四、六级考试报名工作的通知」——
    用户问「四级考试什么时候报名」，返回最新一年的通知才是正确行为，归一化后仍差一个「6月」，
    精确相等会把这种正确答案判成 MISS。

    阈值和 TemporalRanker.FAMILY_SIMILARITY 保持一致，两次判定用的是同一把尺子。
    """
    if not a or not b:
        return False
    if a == b:
        return True
    return lcs(a, b) / min(len(a), len(b)) >= 0.8


def post(path, payload, token=None, timeout=240):
    request = urllib.request.Request(BASE + path, data=json.dumps(payload).encode(), method="POST")
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    return json.loads(urllib.request.urlopen(request, timeout=timeout).read())


def load_gold(path):
    rows = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.strip():
                rows.append(json.loads(line))
    return rows


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gold", default="tools/_gold_set.jsonl")
    parser.add_argument("--tag", default=None)
    parser.add_argument("--mode", default=None,
                        help="检索模式，留空走默认链路：vector / hybrid / rerank（链路），"
                             "tsvector / position（关键词通道实现，用于 A/B）")
    parser.add_argument("--show-fail", type=int, default=8, help="打印几条失败样例")
    parser.add_argument("--replay", default=None,
                        help="不重新调用接口，用已保存的 tools/_eval_<tag>.json 按当前规则重算指标")
    parser.add_argument("--trace", action="store_true",
                        help="走 /api/knowledge/trace 只测检索，不经过大模型（快 4 倍，且不受生成波动影响）")
    parser.add_argument("--judge", default=None,
                        help="指向 judge_gold.py 产出的 json，按「问题是否自带指向性」分层打印指标")
    args = parser.parse_args()

    judge = None
    if args.judge:
        with open(args.judge, encoding="utf-8") as handle:
            judge = json.load(handle)

    if args.replay:
        with open("tools/_eval_%s.json" % args.replay, encoding="utf-8") as handle:
            saved = json.load(handle)
        details = []
        for row in saved["details"]:
            keys = [title_key(name) for name in row["top"]]
            # 一个问题可能有多份都对得上的资料（学院把四个专业各挂一个页面），
            # 命中其中任意一份都算召回成功，所以金标支持多个备选标题
            targets = [title_key(row["gold"])] + [title_key(name) for name in row.get("gold_alt") or []]
            rank = next((i + 1 for i, key in enumerate(keys)
                         if any(same_family(target, key) for target in targets)), None)
            details.append({**row, "rank": rank, "distinct": len(set(keys))})
        report(details, args.show_fail, replay_tag=args.replay, judge=judge)
        return

    token = post("/api/auth/login", {"username": "admin", "password": "123456"})["data"]["token"]
    # 查询缓存默认开着：不清掉的话第二次跑同一份 gold set 会直接复用上次的检索结果，
    # 调参前后看起来一模一样。评测要的是真实链路耗时与排名，先清一次。
    post("/api/knowledge/cache/clear", {}, token)
    gold = load_gold(args.gold)
    print("评测集 %d 条，模式 %s\n" % (len(gold), args.mode or "默认"))

    details = []
    for row in gold:
        if args.trace:
            # trace 直接调 RetrievalService，不经过意图识别、改写和生成。
            # 测检索调参用它：单条从 8 秒降到 2 秒，且排名不会被大模型输出长度之类的东西扰动。
            try:
                data = post("/api/knowledge/trace",
                            {"question": row["question"], "mode": args.mode}, token)["data"]
            except Exception as exc:
                print("  %-4s 调用失败 %s" % (row["qid"], exc))
                continue
            actual_mode = "rerank" if data.get("reranked") else "hybrid"
            names = [item.get("documentName") for item in data.get("final") or []]
            cost_ms = data.get("costMs") or 0
            refused = None
        else:
            payload = {"question": row["question"], "sessionId": "eval-%s-%d" % (row["qid"], int(time.time()))}
            if args.mode:
                # 字段名必须是 retrievalMode。写成 mode 不会报错，Jackson 按未知字段静默丢弃，
                # 结果就是「消融实验」跑的其实是默认链路，两组数字一模一样——这种错最难发现。
                payload["retrievalMode"] = args.mode
            try:
                data = post("/api/chat/ask", payload, token)["data"]
            except Exception as exc:
                print("  %-4s 调用失败 %s" % (row["qid"], exc))
                continue
            actual_mode = data.get("retrievalMode")
            names = [s.get("documentName") for s in (data.get("sources") or [])]
            cost_ms = data.get("retrieveCostMs") or 0
            refused = data.get("refused")

        # 校验模式确实生效，别让参数名写错时的静默降级混进实验结果。
        # 只对「链路模式」校验：tsvector / position 是关键词通道的实现方式，
        # 不影响 reranked 取值，拿它去比会满屏误报。
        if args.mode and args.mode.lower() in ("vector", "hybrid", "rerank") \
                and actual_mode and actual_mode != args.mode.lower():
            print("  %-4s 模式未生效：请求 %s，实际 %s" % (row["qid"], args.mode, actual_mode))

        keys = [title_key(name) for name in names]
        alt = row.get("alt_title_keys") or []
        targets = [row["title_key"]] + alt

        rank = next((i + 1 for i, key in enumerate(keys)
                     if any(same_family(target, key) for target in targets)), None)
        details.append({
            "qid": row["qid"],
            "question": row["question"],
            "gold": row["doc_name"],
            "gold_alt": row.get("alt_names") or [],
            "rank": rank,
            "top": names,
            "distinct": len(set(keys)),
            "n_sources": len(names),
            "refused": refused,
            "cost_ms": cost_ms,
        })

        mark = "OK " if rank == 1 else ("top%d" % rank if rank else "MISS")
        print("  %-4s %-6s %s" % (row["qid"], mark, row["question"]))

    if not details:
        print("没有有效样本")
        return

    report(details, args.show_fail, tag=args.tag, judge=judge)


def print_tiers(details, judge):
    """按「问题本身是否自带指向性」分层看指标。

    起因：120 条 gold 里有一部分问句不带任何限定（「投标截止时间是什么时候？」），
    学校语料里几十份招标公告都能回答，可金标只认其中一份。这类样本无论怎么调检索
    都拿不到分，混在总数里会把真实进步压平——实测两者的 Hit@5 相差 20 多个点，
    所以结论要分层看，不能只报一个总数。
    """
    buckets = {"SPECIFIC": [], "GENERIC": [], "未判": []}
    for row in details:
        verdict = judge.get(row["qid"])
        buckets[verdict if verdict in ("SPECIFIC", "GENERIC") else "未判"].append(row)

    print("按「问题指向性」分层（judge_gold.py 判定，与检索结果无关）：")
    for name in ("SPECIFIC", "GENERIC", "未判"):
        rows = buckets[name]
        if not rows:
            continue
        size = len(rows)
        h1 = sum(1 for r in rows if r["rank"] == 1)
        h3 = sum(1 for r in rows if r["rank"] and r["rank"] <= 3)
        h5 = sum(1 for r in rows if r["rank"] and r["rank"] <= 5)
        mrr = sum(1.0 / r["rank"] for r in rows if r["rank"]) / size
        print("  %-9s n=%3d  Hit@1 %5.1f%%  Hit@3 %5.1f%%  Hit@5 %5.1f%%  MRR %.3f"
              % (name, size, 100.0 * h1 / size, 100.0 * h3 / size, 100.0 * h5 / size, mrr))
    print("=" * 56)


def report(details, show_fail, tag=None, replay_tag=None, judge=None):
    total = len(details)
    hit1 = sum(1 for d in details if d["rank"] == 1)
    hit3 = sum(1 for d in details if d["rank"] and d["rank"] <= 3)
    hit5 = sum(1 for d in details if d["rank"] and d["rank"] <= 5)
    mrr = sum(1.0 / d["rank"] for d in details if d["rank"]) / total
    distinct = statistics.mean(d["distinct"] for d in details)
    costs = [d["cost_ms"] for d in details if d["cost_ms"]]

    print("\n" + "=" * 56)
    print("样本 %d 条%s" % (total, "（离线重算：%s）" % replay_tag if replay_tag else ""))
    print("Hit@1 %.1f%%   Hit@3 %.1f%%   Hit@5 %.1f%%" % (
        hit1 * 100.0 / total, hit3 * 100.0 / total, hit5 * 100.0 / total))
    print("MRR   %.3f" % mrr)
    print("top5 平均不同文档数 %.2f" % distinct)
    if costs:
        print("检索耗时 平均 %d ms / 中位 %d ms" % (sum(costs) / len(costs), statistics.median(costs)))
    print("=" * 56)

    if judge:
        print_tiers(details, judge)

    fails = [d for d in details if not d["rank"]]
    if fails and show_fail:
        print("\n未命中样例（gold 完全没进 top5）：")
        for d in fails[:show_fail]:
            print("  %s %s" % (d["qid"], d["question"]))
            print("     gold : %s" % (d["gold"] or "")[:64])
            for name in d["top"][:3]:
                print("     命中 : %s" % (name or "")[:64])

    if tag:
        out = "tools/_eval_%s.json" % tag
        with open(out, "w", encoding="utf-8") as handle:
            json.dump({"summary": {
                "n": total, "hit1": hit1, "hit3": hit3, "hit5": hit5,
                "mrr": round(mrr, 4), "distinct": round(distinct, 3),
                "avg_cost_ms": round(sum(costs) / len(costs)) if costs else 0,
            }, "details": details}, handle, ensure_ascii=False, indent=2)
        print("\n结果已写入 %s" % out)


if __name__ == "__main__":
    main()
