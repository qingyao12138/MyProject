"""bge-reranker 重排服务。

Java 侧通过 HTTP 调用，返回每个候选段落与问题的相关度分数。

模型：BAAI/bge-reranker-base 的 ONNX 量化版（int8，279MB），
用 onnxruntime 直接推理，不依赖 PyTorch，CPU 上单次 20 条候选约 60~120ms。

启动：
    python tools/rerank_server.py

接口：
    POST /rerank
    {"query": "补办校园卡多少钱", "documents": ["...", "..."], "top_n": 5}
    -> {"results": [{"index": 3, "score": 0.87}, ...], "cost_ms": 74}

    GET /health
    -> {"status": "ok", "model": "bge-reranker-base", "max_length": 512}
"""
import os
import time
import threading

import numpy as np
import onnxruntime as ort
import uvicorn
from fastapi import FastAPI
from pydantic import BaseModel
from tokenizers import Tokenizer

MODEL_DIR = os.environ.get(
    "RERANK_MODEL_DIR",
    os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "models", "bge-reranker-base"),
)
MAX_LENGTH = int(os.environ.get("RERANK_MAX_LENGTH", "512"))
BATCH_SIZE = int(os.environ.get("RERANK_BATCH_SIZE", "8"))
# onnxruntime 的 intra-op 线程数。
# 16 核机器上实测 16 条候选：4 线程 2506ms、8 线程 1738ms、12 线程 1566ms、16 线程 2416ms。
# 开满反而更慢——物理核只有一半，超线程会互相抢，所以上限压在 12。
THREADS = int(os.environ.get(
    "RERANK_THREADS", str(min(12, max(1, os.cpu_count() or 4)))))
# 送进交叉编码器的正文窗口长度（字符）。0 表示整块原文不裁剪。
# 交叉编码器的计算量随 token 数线性增长：整块正文平均 244 token、最长 307，
# 而答案通常只落在其中一两句里，剩下的目录、附件清单、落款都是白算的。
# 但实测裁剪过不了质量关，默认关闭，保留开关只为复现：
#   裁到 240 字：耗时 1895→1425ms（−470ms），Hit@1 42.5%→35.0%（−3 条）、
#   MRR 0.517→0.471，40 条里有 11 条名次变动。
# 掉的是 top1 而不是召回，说明窗口挑的是「与问题字面最密的那句」，
# 常常是套话式的总述句，真正含日期/金额的那句被裁在窗外——
# 对比之下整块正文才能让模型看到「这句在讲什么、后面跟的是什么」。
TRIM = int(os.environ.get("RERANK_TRIM", "0"))

# 同时进 ONNX 的请求数上限。
# session 的 intra-op 线程池是进程内共享的：8 个请求各要 12 线程时不会真开 96 个，
# 而是排在同一条队列上互相拖慢，单次从 1.2s 涨到 6~10s，客户端就判超时降级了。
# 压在 4 路以内，让每个请求都能用满线程，整体吞吐反而更稳。
# 客户端（RerankClient）另有 4 路并发限制，这里是服务端兜底。
MAX_CONCURRENT = int(os.environ.get("RERANK_MAX_CONCURRENCY", "4"))
SEMAPHORE = threading.Semaphore(MAX_CONCURRENT)


def load():
    tokenizer = Tokenizer.from_file(os.path.join(MODEL_DIR, "tokenizer.json"))
    tokenizer.enable_truncation(max_length=MAX_LENGTH)
    tokenizer.enable_padding(pad_id=1, pad_token="<pad>")

    options = ort.SessionOptions()
    options.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
    options.intra_op_num_threads = THREADS
    options.inter_op_num_threads = 1
    session = ort.InferenceSession(
        os.path.join(MODEL_DIR, "model.onnx"), options, providers=["CPUExecutionProvider"]
    )
    return tokenizer, session


tokenizer, session = load()
INPUT_NAMES = [item.name for item in session.get_inputs()]
OUTPUT_NAME = session.get_outputs()[0].name
print("模型已加载：%s" % MODEL_DIR)
print("输入张量：%s，输出：%s" % (INPUT_NAMES, OUTPUT_NAME))
print("线程数 %d，批大小 %d，最大长度 %d，裁剪 %s"
      % (THREADS, BATCH_SIZE, MAX_LENGTH, ("%d 字" % TRIM) if TRIM else "关"))

app = FastAPI(title="bge-reranker")


class RerankRequest(BaseModel):
    query: str
    documents: list[str]
    top_n: int | None = None


def pick_window(text, query, size):
    """
    在长正文里挑一段与问题字符重合度最高的窗口。

    只按两字滑动窗口统计重合，不做分词——中文没有空格，而这一步的目的是「定位哪几句
    在讲这件事」，不是精确匹配。命中位置做前缀和，再滑一次找最密的区间，两次 O(n) 。
    """
    if size <= 0 or len(text) <= size:
        return text
    grams = {query[i:i + 2] for i in range(len(query) - 1)}
    if not grams:
        return text[:size]

    hits = [0] * len(text)
    for gram in grams:
        start = text.find(gram)
        while start >= 0:
            hits[start] += 1
            start = text.find(gram, start + 1)

    prefix = [0] * (len(text) + 1)
    for index, value in enumerate(hits):
        prefix[index + 1] = prefix[index] + value

    best_start, best_score = 0, -1
    limit = len(text) - size
    for start in range(0, limit + 1, 8 if limit > 400 else 1):
        score = prefix[start + size] - prefix[start]
        if score > best_score:
            best_score, best_start = score, start
    # 窗口不能从词中间起头：往右挪到最近的句读之后，观感与语义都更完整
    if best_start > 0:
        for offset in range(best_start, min(len(text), best_start + 40)):
            if text[offset] in "。！？；\n":
                best_start = offset + 1
                break
    return text[best_start:best_start + size]


def score_batch(query, documents):
    """query 与每篇文档做交叉编码，输出 0~1 相关度。"""
    if TRIM > 0:
        documents = [pick_window(doc, query, TRIM) for doc in documents]
    # encode_batch 才会按批内最长序列补齐，逐条 encode 拿不到等长矩阵
    encodings = tokenizer.encode_batch([(query, doc) for doc in documents])
    ids = np.array([e.ids for e in encodings], dtype=np.int64)
    mask = np.array([e.attention_mask for e in encodings], dtype=np.int64)

    feeds = {"input_ids": ids, "attention_mask": mask}
    if "token_type_ids" in INPUT_NAMES:
        feeds["token_type_ids"] = np.array([e.type_ids for e in encodings], dtype=np.int64)

    logits = session.run([OUTPUT_NAME], feeds)[0]
    # XLM-R 分类头输出单个 logit，sigmoid 归一化到 0~1
    logits = np.asarray(logits).reshape(len(documents), -1)[:, 0]
    return 1.0 / (1.0 + np.exp(-logits))


@app.post("/rerank")
def rerank(request: RerankRequest):
    start = time.perf_counter()
    documents = request.documents or []
    if not documents:
        return {"results": [], "cost_ms": 0}

    wait_start = time.perf_counter()
    with SEMAPHORE:
        wait_ms = round((time.perf_counter() - wait_start) * 1000)
        scores = []
        for begin in range(0, len(documents), BATCH_SIZE):
            batch = documents[begin:begin + BATCH_SIZE]
            scores.extend(score_batch(request.query, batch).tolist())

    ranked = sorted(
        ({"index": index, "score": round(float(score), 6)} for index, score in enumerate(scores)),
        key=lambda item: item["score"],
        reverse=True,
    )
    if request.top_n:
        ranked = ranked[:request.top_n]

    return {"results": ranked, "cost_ms": round((time.perf_counter() - start) * 1000),
            "wait_ms": wait_ms}


@app.get("/health")
def health():
    return {"status": "ok", "model": "bge-reranker-base", "max_length": MAX_LENGTH, "trim": TRIM}


if __name__ == "__main__":
    port = int(os.environ.get("RERANK_PORT", "8010"))
    # 默认只听回环：本机自举拉起的场景不需要对外开放。
    # 容器里必须设 RERANK_HOST=0.0.0.0，否则只有容器自己能连，backend 容器连不上。
    host = os.environ.get("RERANK_HOST", "127.0.0.1")
    uvicorn.run(app, host=host, port=port, log_level="warning")
