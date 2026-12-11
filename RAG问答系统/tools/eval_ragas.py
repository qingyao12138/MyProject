"""
生成侧四项指标评测：faithfulness / answer_relevancy / context_precision / context_recall。

为什么不 pip install ragas：
    官方包默认走 OpenAI 接口，接本地 Ollama 要再叠一层 langchain-ollama，装下来
    十几个依赖互相锁版本；而它输出的分数还得依赖其内部的英文 prompt 模板，中文
    裁判模型在上面经常跑偏。这里按 RAGAS 论文（Es et al., 2023）的原始公式自己算，
    裁判换成 eval_answerable.py 已在用的本地 qwen2.5:7b，口径与论文一致、行为可控。

    四项指标都是「先让模型做分解判定，再按公式聚合」，模型只回答 0/1，
    分数由代码算——避免让 7B 直接给 0~1 的小数（它给分高度集中在 0.8）。

三个阶段的产物都落盘，跑一半中断可以直接续：
    tools/_ragas_raw.jsonl   collect 阶段：问题 / 系统答案 / 检索到的上下文
    tools/_ragas_ref.jsonl   oracle 阶段：参考答案（只依据金标文档生成）
    tools/_ragas_<tag>.json  judge 阶段：逐条指标 + 汇总

为什么参考答案要用 oracle 生成：
    context_recall 按定义需要一份「标准答案」拆成断言，再数多少条能被检索上下文
    覆盖。gold 集里只有 doc_id 和 snippet，没有人工标答。做法是**只把金标文档
    全文**喂给模型写答案，不看检索结果、也不看被测系统的答案——这样参考答案
    只依赖金标，不与被测链路形成循环论证。

用法：
    python tools/eval_ragas.py --limit 40 --tag base40
    python tools/eval_ragas.py --only judge --tag base40     # 只重算分数，不重跑接口
    python tools/eval_ragas.py --only collect --limit 120    # 只采数据，夜里慢慢跑
"""

import argparse
import concurrent.futures as futures
import json
import math
import os
import re
import statistics
import subprocess
import sys
import time
import urllib.request

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

BASE = "http://127.0.0.1:8080"
OLLAMA = "http://127.0.0.1:11434"
JUDGE_MODEL = "qwen2.5:7b"    # 裁判：不带思考链，判定类任务比 9B 稳且快
EMBED_MODEL = "bge-m3"        # 与向量库同一个嵌入模型，答案相关性才有可比性
PG_CONTAINER = "rag-postgres"
PG_DB = "student_rag"

RAW = "tools/_ragas_raw.jsonl"
REF = "tools/_ragas_ref.jsonl"

CTX_TOP_K = 5          # 与线上返回给用户的资料条数一致
# 单段必须取全 rag.window.max-chars（1200 字）。早先按 900 字截，恰好把《教职工
# 纪律处分暂行规定》的「（十）连续旷工15天…」切在外面，答案明明有据，faithfulness
# 被判成 0。评测自己截断资料，等于凭空制造幻觉。
CTX_CHARS = 1200
REF_CHARS = 6000       # oracle 生成参考答案时金标全文的预算

# 系统提示（RagServiceImpl 第 7 条 c）让模型主动申明「检索结果的时效局限」，
# 这类句子是对系统自身状态的元陈述，不是对文档内容的事实断言。不剔掉的话，
# 每条基于旧文档的答案都会白扣一条「无支撑断言」——实测 3 条样本里有 2 条因此
# 从 1.00 掉到 0.67 / 0.50，faithfulness 被系统性低估。
# 只匹配提示词里固定下来的措辞，宁可漏删也不误删真实答案内容。
BOILERPLATE = re.compile(r"目前只检索到[^。\n]*。?|以官方最新通知为准[^。\n]*。?")


def strip_boilerplate(answer):
    return BOILERPLATE.sub("", answer or "").strip()


# 「没有作答」的答案没有断言可判：拆不出断言，faithfulness 分母是 0。
# 这时记 0 分是错的——它什么都没编造，只是没回答；而记 1 分也不对，会掩盖失败。
# 正确的处理是记为「不适用」，从均值里排除，失败本身由拒答率那一栏去体现。
NON_ANSWER = re.compile(r"未提及|未涉及|无法回答|没有找到|未找到|暂无相关|无法确定")


def is_non_answer(answer):
    text = strip_boilerplate(answer)
    return len(text) < 8 or (len(text) < 40 and bool(NON_ANSWER.search(text)))


# ---------------------------------------------------------------- 基础设施

def post(url, payload, token=None, timeout=300):
    request = urllib.request.Request(url, data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8"))


def ask_llm(prompt, num_predict=300, retries=2):
    """调本地裁判模型，重试两次顶住偶发的空返回。"""
    for attempt in range(retries + 1):
        try:
            body = post(OLLAMA + "/api/generate",
                        {"model": JUDGE_MODEL, "prompt": prompt, "stream": False,
                         "options": {"temperature": 0, "num_predict": num_predict}},
                        timeout=600)
            text = (body.get("response") or "").strip()
            if text:
                return text
        except Exception as exc:                      # noqa: BLE001
            if attempt == retries:
                print("    [裁判调用失败] %s" % exc, file=sys.stderr)
    return ""


def embed(texts):
    if not texts:
        return []
    body = post(OLLAMA + "/api/embed", {"model": EMBED_MODEL, "input": texts}, timeout=300)
    return body.get("embeddings") or []


def cosine(a, b):
    dot = sum(x * y for x, y in zip(a, b))
    na = math.sqrt(sum(x * x for x in a))
    nb = math.sqrt(sum(y * y for y in b))
    return dot / (na * nb) if na and nb else 0.0


def load_jsonl(path):
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as handle:
        return [json.loads(line) for line in handle if line.strip()]


def append_jsonl(path, row):
    with open(path, "a", encoding="utf-8") as handle:
        handle.write(json.dumps(row, ensure_ascii=False) + "\n")


# ---------------------------------------------------------------- 阶段一：采集

def stage_collect(gold, token, limit):
    """逐条问系统，把答案与检索上下文原样存下来。

    清一次查询缓存：不清的话第二次跑会复用上次的检索结果，调参前后看起来一模一样。
    """
    post(BASE + "/api/knowledge/cache/clear", {}, token)
    done = {row["qid"] for row in load_jsonl(RAW)}
    todo = [item for item in gold if item["qid"] not in done][:limit]
    print("采集：已完成 %d 条，本轮要跑 %d 条" % (len(done), len(todo)))

    for index, item in enumerate(todo, 1):
        started = time.time()
        try:
            data = post(BASE + "/api/chat/ask",
                        {"question": item["question"],
                         "sessionId": "ragas-%s-%d" % (item["qid"], int(started))},
                        token, timeout=600)["data"]
        except Exception as exc:                      # noqa: BLE001
            print("  %-4s 失败 %s" % (item["qid"], exc))
            continue
        contexts = [{"name": s.get("documentName") or "",
                     "content": (s.get("content") or "")[:CTX_CHARS]}
                    for s in (data.get("sources") or [])[:CTX_TOP_K]]
        append_jsonl(RAW, {
            "qid": item["qid"], "question": item["question"],
            "gold": item["doc_name"], "doc_id": item["doc_id"],
            "answer": data.get("answer") or "",
            "refused": bool(data.get("refused")),
            "contexts": contexts,
            # 脚本不传 thinkLevel，走 application.yml 的默认档位（low）——评测要反映
            # 用户真实拿到的那条链路，不能为了跑得快偷偷关思考。返回体里没有档位字段，
            # 所以在这里记成 default 而不是去读一个恒为 null 的值。
            "think_level": "default",
            "cost_ms": round((time.time() - started) * 1000),
            "retrieve_ms": data.get("retrieveCostMs"),
        })
        print("  %-4s %5.1fs ctx=%d ans=%d字 %s" % (
            item["qid"], time.time() - started, len(contexts),
            len(data.get("answer") or ""), item["question"][:26]))


# ---------------------------------------------------------------- 阶段二：参考答案

def gold_fulltext(doc_id):
    """金标文档全文。正文只在 document_chunks 里，按 id 顺序拼回去。"""
    sql = ("select string_agg(content, ' ' order by id) from document_chunks "
           "where document_id = %d" % int(doc_id))
    completed = subprocess.run(
        ["docker", "exec", PG_CONTAINER, "psql", "-U", "postgres", "-d", PG_DB, "-t", "-A", "-c", sql],
        capture_output=True, text=True, encoding="utf-8", errors="replace")
    return (completed.stdout or "").strip()


REF_PROMPT = """下面是一份学校官方文件。请只依据这份文件，回答学生的问题。

要求：
- 只写文件里明确写了的内容，文件没提的就说明「文件未涉及」；
- 答案要完整，把办理条件、时间、地点、材料、流程等要素都写进去，学生看完能照做；
- 不要引用文件以外的知识，不要加开场白，直接给答案。

文件：
%s

问题：%s

答案："""


def stage_oracle(limit):
    raw = load_jsonl(RAW)
    done = {row["qid"] for row in load_jsonl(REF)}
    todo = [row for row in raw if row["qid"] not in done][:limit]
    print("参考答案：已完成 %d 条，本轮要跑 %d 条" % (len(done), len(todo)))

    for index, row in enumerate(todo, 1):
        text = gold_fulltext(row["doc_id"])
        if not text:
            print("  %-4s 金标文档 %s 取不到全文，跳过" % (row["qid"], row["doc_id"]))
            continue
        reference = ask_llm(REF_PROMPT % (text[:REF_CHARS], row["question"]), num_predict=500)
        if not reference:
            print("  %-4s 参考答案生成失败" % row["qid"])
            continue
        append_jsonl(REF, {"qid": row["qid"], "reference": reference})
        print("  %-4s %d字 %s" % (row["qid"], len(reference), row["question"][:26]))


# ---------------------------------------------------------------- 阶段三：裁判

SPLIT_PROMPT = """把下面这段文字拆成若干条独立断言。每条断言是一个可以被事实核查的短句，
只包含一个事实。不要合并，不要改写原意，不要补充原文没有的内容。

文字：
%s

只输出 JSON 数组，不要任何解释：
["断言1", "断言2"]"""

VERDICT_PROMPT = """判断下面每条断言能否被给定资料支持。

判定标准：
- 资料里明确写了，或可以直接推出，算支持(1)；
- 资料根本没提、说的是另一件事、数字或时间对不上，算不支持(0)；
- 不要用资料以外的常识补全。

资料：
%s

断言：
%s

只输出一行，共 %d 个数，按断言顺序对应每条断言，用空格分开。
1 表示支持，0 表示不支持。不要输出任何文字、标点或解释。"""


# 答案里常有一类句子是在说「资料本身」的情况，而不是对事实的断言：
# 「资料中未提及 X」「现有资料只提到……未明确具体日期」。
# 拿它去问「这段资料支持这句话吗」是个悖论——它描述的正是资料的缺失，
# 判 0 会把「老实说没查到」倒扣成「编造」。G017 就因为这一句从 1.0 掉到 0.0。
META_CLAIM = re.compile(
    r"^(?:现有|以上|这些|全部|目前)?(?:资料|文档|检索结果|信息)[^。]{0,20}(?:未|没有|无法|仅|均)"
    r"|未提及|未涉及|未明确|未收录|无法(?:回答|确定|从资料|根据资料)"
    r"|建议(?:咨询|关注|联系|查看)|请(?:咨询|关注|联系)"
    r"|最新安排可能尚未发布|均为往年[^。]{0,10}通知|暂无[^。]{0,8}(?:最新|相关|安排|通知)")


def drop_meta_claims(claims):
    """元陈述剔除 + 碎片过滤。

    「建议咨询教务处」是兜底话术，不是对文档内容的事实断言——判 0 等于把
    「提醒学生去问正确部门」倒扣成编造。G008 就因为这一句整条 F 掉到 0。
    拆断言偶尔会拆出「具体请」这类残句（SPLIT_PROMPT 把一句话从括号处切开了），
    长度不足 6 字的丢弃，避免它们混进分母。
    """
    return [claim for claim in claims
            if len(claim) >= 6 and not META_CLAIM.search(claim)]


def split_claims(text):
    """拆断言。7B 偶尔会在 JSON 前后带解释，这里只抓第一个完整数组。

    引用标号（答案里的 [1] [3]）先剥掉：断言里带着 "[3]" 去问模型"资料支持吗"，
    容易被理解成"这条断言引用的是第 3 段吗"，把语义判断带偏。
    """
    text = re.sub(r"\[\d+\]", "", (text or "")).strip()
    if not text:
        return []
    answer = ask_llm(SPLIT_PROMPT % text[:1500], num_predict=400)
    matched = re.search(r"\[[\s\S]*\]", answer)
    if not matched:
        # 退化成按句号切，至少不让整条样本变成 0 分
        parts = [part.strip() for part in re.split(r"[。；\n]", text) if len(part.strip()) > 6][:8]
        return drop_meta_claims(parts)
    try:
        claims = json.loads(matched.group(0))
    except json.JSONDecodeError:
        parts = [part.strip() for part in re.split(r"[。；\n]", text) if len(part.strip()) > 6][:8]
        return drop_meta_claims(parts)
    return drop_meta_claims([str(claim).strip() for claim in claims if str(claim).strip()][:10])


def parse_flags(answer, n):
    """从「一行 n 个 0/1」里取判定，失败返回 None。

    最早的写法是让模型逐行填 `1=<0/1>`，7B 直接把模板抄了回来，而正则从
    `<0/1>` 里抓到了 0——三段资料全判不相关，precision 恒为 0，看起来像检索
    质量崩了。改成输出纯数字序列后模型无从抄错。解析仍做两级：
    先找一行全是数字的（严格），不行再按单个 0/1 捞（宽松），捞不够就当失败。
    """
    text = answer or ""
    for candidate in text.splitlines():
        parts = candidate.replace(",", " ").replace("，", " ").split()
        if len(parts) >= n and all(part in ("0", "1") for part in parts[:n]):
            return [int(part) for part in parts[:n]]
    tokens = re.findall(r"(?<![\d.])[01](?![\d.])", text)
    if len(tokens) < n:
        return None
    return [int(token) for token in tokens[:n]]


def verdict_or_retry(prompt, n, num_predict):
    """判定是一次性短任务，解析失败说明输出跑偏，换一次重试足够。"""
    for _ in range(2):
        flags = parse_flags(ask_llm(prompt, num_predict=num_predict), n)
        if flags is not None:
            return flags
    return [0] * n


def render_claims(claims):
    return "\n".join("%d. %s" % (i + 1, claim) for i, claim in enumerate(claims))


def literal_coverage(claim, segments):
    """断言文本在资料中的字面覆盖率（8 字滑窗，取全部段落）。

    RAG 答案的常态是「改写 + 逐字引用」混合。逐字引用的部分模型也会判错——
    G039 的断言「本科基础课教学原则上应由副教授职称以上教师承担」逐字出现在
    《教师教学工作规范》里，7B 单条单段判仍然给 0，且复测结果不可复现。
    字面匹配是确定性的：覆盖率高的直接算支持，不必赌模型的注意力。
    阈值 0.8 以下的（改写句、拼接句）仍交模型判。
    """
    body = "\n".join(segment.split("】", 1)[-1] for segment in segments)
    text = re.sub(r"[\s。；，、]", "", claim)
    if len(text) < 10:
        return 0.0
    window = 8
    total = len(text) - window + 1
    hits = sum(1 for i in range(total) if text[i:i + window] in body)
    return hits / total if total else 0.0


LITERAL_THRESHOLD = 0.8


def judge_claims(claims, segments):
    """字面覆盖预检 → 合并判 → 判 0 的逐段复核，任一命中即算支持。

    为什么不能只合并判：5 段资料拼起来约 6000 字，7B 在长文里定位单句的能力明显
    下降，《教职工纪律处分暂行规定》里白纸黑字写着「（十）连续旷工 15 天…给予
    开除处分」，答案几乎是原文照抄，合并判却给 0。
    为什么不能一上来就逐段判：那是 5 倍调用量，绝大多数断言合并判一次就过了。
    所以只在出 0 分时复核，把「贵」用在有争议的断言上。
    """
    if not claims:
        return []
    flags = []
    pending = []                       # 字面覆盖不够、需要模型判的断言
    for i, claim in enumerate(claims):
        if literal_coverage(claim, segments) >= LITERAL_THRESHOLD:
            flags.append(1)
        else:
            flags.append(None)
            pending.append(i)

    if pending:
        subset = [claims[i] for i in pending]
        sub_flags = verdict_or_retry(
            VERDICT_PROMPT % ("\n\n".join(segments), render_claims(subset), len(subset)),
            len(subset), 24 + 6 * len(subset))
        for i, flag in zip(pending, sub_flags):
            flags[i] = flag

    failed = [i for i, flag in enumerate(flags) if not flag]
    for segment in segments:
        if not failed:
            break
        subset = [claims[i] for i in failed]
        sub_flags = verdict_or_retry(
            VERDICT_PROMPT % (segment, render_claims(subset), len(subset)),
            len(subset), 24 + 6 * len(subset))
        for index, flag in zip(failed, sub_flags):
            if flag:
                flags[index] = 1
        failed = [i for i in failed if not flags[i]]
    return [int(flag) for flag in flags]


def metric_faithfulness(answer, segments):
    cleaned = strip_boilerplate(answer)
    if is_non_answer(cleaned):
        return None, 0, []
    claims = split_claims(cleaned)
    if not claims:
        return None, 0, []
    verdicts = judge_claims(claims, segments)
    return sum(verdicts) / len(claims), len(claims), list(zip(claims, verdicts))


def metric_context_recall(reference, segments):
    claims = split_claims(reference)
    if not claims:
        return 0.0, 0, []
    verdicts = judge_claims(claims, segments)
    return sum(verdicts) / len(claims), len(claims), list(zip(claims, verdicts))


REVERSE_PROMPT = """根据下面这段回答，倒推 3 个这段回答能够解答的学生问题。
问题要具体，像学生真的会问的那样，不要重复，不要解释。

回答：
%s

只输出 3 行，每行一个问题，不要编号，不要其他文字。"""


def metric_answer_relevancy(question, answer):
    """RAGAS 原式：由答案反向生成问题，算与原问题的平均余弦相似度。

    用嵌入而不是让裁判打分，是因为「答案有没有答在问题上」本质是语义距离问题，
    7B 打分在这种尺度上分辨力很差（实测十条全给 0.9）。
    """
    if is_non_answer(answer):
        return None, []
    answer = strip_boilerplate(answer)
    generated = [line.strip(" -·0123456789.、") for line in
                 ask_llm(REVERSE_PROMPT % answer[:1200], num_predict=200).splitlines()]
    generated = [line for line in generated if len(line) > 4][:3]
    if not generated:
        return 0.0, []
    vectors = embed([question] + generated)
    if len(vectors) < 2:
        return 0.0, generated
    base = vectors[0]
    scores = [cosine(base, vector) for vector in vectors[1:]]
    return sum(scores) / len(scores), generated


PRECISION_PROMPT = """判断下面每一段资料对回答这个问题有没有用。

有用的标准：这段资料里有回答问题所需的信息，学生看这一段就能拿到答案或关键线索。
只是主题相近、讲的是同类另一件事的，算没用(0)。

问题：%s

资料：
%s

只输出一行，共 %d 个数，按资料 1 到 %d 的顺序对应，用空格分开。
1 表示有用，0 表示没用。不要输出任何文字、标点或解释。"""


def metric_context_precision(question, contexts):
    """RAGAS 的加权平均精度：越靠前且相关的资料贡献越大。

        AP = Σ_k (precision@k × v_k) / Σ_k v_k

    不能简单算「相关条数 / 总条数」：那样把排在第 5 位的正确资料和第 1 位的
    算成一样，而检索排序恰恰是这个系统花了最多功夫的地方。
    """
    if not contexts:
        return 0.0, []
    blocks = "\n\n".join("[%d] %s" % (i + 1, ctx["content"][:CTX_CHARS])
                         for i, ctx in enumerate(contexts))
    flags = verdict_or_retry(
        PRECISION_PROMPT % (question, blocks, len(contexts), len(contexts)),
        len(contexts), 24 + 6 * len(contexts))
    relevant = sum(flags)
    if relevant == 0:
        return 0.0, flags
    total, hit = 0.0, 0
    for k, flag in enumerate(flags, 1):
        hit += flag
        if flag:
            total += hit / k
    return total / relevant, flags


# ---------------------------------------------------------------- 聚合与报告

def segments_of(contexts):
    """每段资料带上标题单独成块。

    标题不能省：五段里有三段都讲「报到注册」，模型分不清哪句出自哪份文件，
    判定时会把 A 文件的结论当成 B 文件的证据。
    分段而不是拼成一大坨，是为了让 judge_claims 能逐段复核。
    """
    return ["【%s】\n%s" % (ctx["name"], ctx["content"]) for ctx in contexts]


def stage_judge(tag, limit, workers):
    raw = load_jsonl(RAW)
    refs = {row["qid"]: row["reference"] for row in load_jsonl(REF)}
    rows = [row for row in raw if row["qid"] in refs][:limit or None]
    missing = len(raw) - len(rows)
    print("判定：样本 %d 条%s" % (len(rows), "（%d 条缺参考答案，已跳过）" % missing if missing else ""))

    def score(row):
        question = row["question"]
        segments = segments_of(row["contexts"])
        faith, n_claim, faith_detail = metric_faithfulness(row["answer"], segments)
        recall, n_ref, recall_detail = metric_context_recall(refs[row["qid"]], segments)
        relevancy, reverse = metric_answer_relevancy(question, row["answer"])
        precision, flags = metric_context_precision(question, row["contexts"])
        return {
            "qid": row["qid"], "question": question, "gold": row["gold"],
            "refused": row["refused"], "think_level": row["think_level"],
            "answer": row["answer"], "reference": refs[row["qid"]],
            "answer_clean": strip_boilerplate(row["answer"]),
            "faithfulness": round(faith, 4) if faith is not None else None,
            "n_answer_claims": n_claim,
            "answer_relevancy": round(relevancy, 4) if relevancy is not None else None,
            "reverse_questions": reverse,
            "context_precision": round(precision, 4), "precision_flags": flags,
            "context_recall": round(recall, 4), "n_ref_claims": n_ref,
            "claims": [{"text": text, "ok": verdict} for text, verdict in faith_detail],
            "ref_claims": [{"text": text, "ok": verdict} for text, verdict in recall_detail],
            "contexts": [{"name": ctx["name"], "content": ctx["content"]} for ctx in row["contexts"]],
        }

    started = time.time()
    details = []
    with futures.ThreadPoolExecutor(max_workers=workers) as pool:
        # 2 并发就够：Ollama 单模型本身是排队的，开太多只是把 prompt cache 挤掉
        for index, result in enumerate(pool.map(score, rows), 1):
            details.append(result)
            print("  [%d/%d] %-4s F %s  R %s  P %.2f  C %.2f  %s" % (
                index, len(rows), result["qid"], cell(result["faithfulness"]),
                cell(result["answer_relevancy"]), result["context_precision"],
                result["context_recall"], result["question"][:22]))

    report(details, tag, time.time() - started)


def summary_of(rows):
    """均值跳过 None：那几条是「没有作答」，在 faithfulness / relevancy 上没有值，
    不是 0。硬当 0 算会把「没回答」和「答错」混为一谈，均值被拉低又说不清原因。"""
    def avg(key):
        values = [row[key] for row in rows if row.get(key) is not None]
        return round(statistics.mean(values), 4) if values else None

    scored = [row for row in rows if row.get("faithfulness") is not None]
    return {
        "n": len(rows),
        "n_scored": len(scored),
        "faithfulness": avg("faithfulness"),
        "answer_relevancy": avg("answer_relevancy"),
        "context_precision": avg("context_precision"),
        "context_recall": avg("context_recall"),
        "answer_chars": round(statistics.mean([len(row["answer"]) for row in rows])) if rows else 0,
    }


def cell(value):
    return "  -  " if value is None else "%.3f" % value


def report(details, tag, cost):
    normal = [row for row in details if not row["refused"]]
    refused = [row for row in details if row["refused"]]
    overall = summary_of(details)

    print("\n" + "=" * 62)
    print("RAGAS 四项（生成侧）  样本 %d 条  耗时 %.1f 分钟" % (len(details), cost / 60))
    for label, rows in (("全部", details), ("正常作答", normal), ("拒答", refused)):
        if not rows:
            continue
        stat = summary_of(rows)
        print("  %-6s n=%3d(可评%3d)  faithfulness %s  relevancy %s  precision %s  recall %s"
              % (label, stat["n"], stat["n_scored"], cell(stat["faithfulness"]),
                 cell(stat["answer_relevancy"]), cell(stat["context_precision"]),
                 cell(stat["context_recall"])))
    print("=" * 62)

    # 拒答单列一档：库里确实没有的问题，拒答是正确行为，但它的四项指标天然难看，
    # 混进总数会把真实水平拉低，结论要分层看（与 eval_retrieval 的分层同理）。
    if refused:
        print("拒答 %d 条占 %.0f%%，这些题的四项指标不参与「正常作答」的比较"
              % (len(refused), 100.0 * len(refused) / len(details)))

    worst = sorted([row for row in details if row["faithfulness"] is not None],
                   key=lambda row: row["faithfulness"])[:3]
    if worst:
        print("\n忠实度最低的三条（答案里有资料没支撑的内容）：")
        for row in worst:
            print("  %s F=%.2f %s" % (row["qid"], row["faithfulness"], row["question"][:30]))
            for claim in row["claims"]:
                if not claim["ok"]:
                    print("     无支撑：%s" % claim["text"][:50])

    out = "tools/_ragas_%s.json" % tag
    with open(out, "w", encoding="utf-8") as handle:
        json.dump({"summary": overall, "normal": summary_of(normal),
                   "refused": summary_of(refused), "cost_sec": round(cost),
                   "judge_model": JUDGE_MODEL, "embed_model": EMBED_MODEL,
                   "details": details}, handle, ensure_ascii=False, indent=2)
    print("\n结果已写入 %s" % out)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gold", default="tools/_gold_v5.jsonl")
    parser.add_argument("--tag", default="base")
    parser.add_argument("--limit", type=int, default=40, help="样本条数，0 表示全部")
    parser.add_argument("--only", choices=["collect", "oracle", "judge"], default=None,
                        help="只跑某一个阶段；留空按 collect → oracle → judge 顺序跑")
    parser.add_argument("--workers", type=int, default=2, help="判定阶段并发数")
    args = parser.parse_args()

    limit = args.limit if args.limit > 0 else 10 ** 9
    with open(args.gold, encoding="utf-8") as handle:
        gold = [json.loads(line) for line in handle if line.strip()][:limit]

    if args.only in (None, "collect"):
        token = post(BASE + "/api/auth/login",
                     {"username": "admin", "password": "123456"})["data"]["token"]
        stage_collect(gold, token, limit)
    if args.only in (None, "oracle"):
        stage_oracle(limit)
    if args.only in (None, "judge"):
        stage_judge(args.tag, limit, args.workers)


if __name__ == "__main__":
    main()
