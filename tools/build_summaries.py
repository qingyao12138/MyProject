"""
批量构建文档摘要索引（文档级粗粒度召回层）。

分两步走，顺序不能颠倒：
  1. extractive —— 文件名 + 章节标题 + 首段拼装，不调模型。先把全库铺满，
     保证文档级召回没有覆盖空洞（新库 2 万篇约 5~15 分钟，瓶颈在 bge-m3 编码）；
  2. llm        —— 让对话模型读节选写自然语言摘要，覆盖第 1 步的结果，按批精化。
     这一步慢且花钱，可以只跑重点文档，或者分批跑几天，随时中断都不影响检索。

用法：
    python tools/build_summaries.py                    # 先铺满全库
    python tools/build_summaries.py --mode llm --limit 200 --concurrency 4
    python tools/build_summaries.py --stats-only       # 只看覆盖率

断点续跑：接口自身只处理"还没做过"的文档，脚本被中断后重跑会自动跳过已完成的。
"""

import argparse
import json
import sys
import time
import urllib.request

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

BASE = "http://127.0.0.1:8080"


def call(path, payload=None, token=None, method=None, timeout=7200):
    # timeout 必须大于一批的最长耗时：500 篇 × 3.8s ≈ 32 分钟，曾用默认 30 分钟
    # 客户端先超时断开（服务端线程倒是会继续跑完，但脚本本身崩了）。取 2 小时兜底。
    data = json.dumps(payload).encode() if payload is not None else None
    request = urllib.request.Request(BASE + path, data=data, method=method or ("POST" if data else "GET"))
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode())


def login(username="admin", password="123456"):
    """admin/123456 是 database/init.sql 里种的管理员账号"""
    body = call("/api/auth/login", {"username": username, "password": password})
    # 后端 Result 包装，token 在 data 里；字段名历史上变过，两种都认
    data = body.get("data") or {}
    token = data.get("token") or data.get("accessToken") or body.get("token")
    if not token:
        print("登录失败，返回：", json.dumps(body, ensure_ascii=False)[:300])
        sys.exit(1)
    return token


def stats(token):
    return call("/api/knowledge/summaries/stats", token=token).get("data") or {}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mode", default="extractive", choices=["extractive", "llm"])
    parser.add_argument("--limit", type=int, default=400, help="每批处理多少篇（一批约 25 分钟，别超过客户端超时）")
    parser.add_argument("--concurrency", type=int, default=4, help="llm 模式的并发数")
    parser.add_argument("--rounds", type=int, default=100, help="最多跑几批，防止脚本无限循环")
    parser.add_argument("--stats-only", action="store_true")
    args = parser.parse_args()

    token = login()
    before = stats(token)
    print("当前覆盖：", json.dumps(before, ensure_ascii=False))
    if args.stats_only:
        return

    start = time.time()
    for round_index in range(1, args.rounds + 1):
        query = f"?mode={args.mode}&limit={args.limit}&concurrency={args.concurrency}"
        body = call("/api/knowledge/summaries/build" + query, payload={}, token=token)
        data = body.get("data") or {}
        built = data.get("built", 0)
        failed = data.get("failed", 0)
        print(f"第 {round_index} 批：新增 {built} 篇，失败 {failed} 篇，耗时 {data.get('costMs', 0) / 1000:.1f}s")
        # 注意：返回体里的 missing 是「连抽取式摘要都没有的文档数」（extractive 铺满后恒为 0），
        # 不是「还没被 llm 精化的数」——曾拿它当退出条件，第一批跑完就 break。
        # 正确的退出判断是 built == 0：pending 为空（全部做完）或模型全挂（failed == limit）
        # 都会导致 built 为 0，继续跑只是空转；是哪种情况看打印出来的 failed 就能分辨。
        if built == 0:
            print("本轮一篇都没做成（剩余全部完成或模型不可用），停止")
            break

    after = stats(token)
    print("完成，覆盖：", json.dumps(after, ensure_ascii=False), f"总耗时 {(time.time() - start) / 60:.1f} 分钟")


if __name__ == "__main__":
    main()
