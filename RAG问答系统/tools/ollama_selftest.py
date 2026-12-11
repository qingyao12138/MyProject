# -*- coding: utf-8 -*-
"""
Ollama 本地模型自检 —— 确认对话模型和向量模型都能调用。

用法：
    python tools/ollama_selftest.py

只依赖标准库，不需要装 ollama / openai 包。
"""
import json
import sys
import time
import urllib.request

BASE = "http://127.0.0.1:11434"
CHAT_MODEL = "qwen2.5:7b"
EMBED_MODEL = "bge-m3"


def post(path, payload, timeout=180):
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8"))


def get(path, timeout=10):
    with urllib.request.urlopen(BASE + path, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8"))


def main():
    print("=" * 56)
    print("1) 服务与模型清单")
    print("=" * 56)
    try:
        tags = get("/api/tags")
    except Exception as e:
        print(f"   [失败] 连不上 {BASE}：{e}")
        print("   先确认 Ollama 已启动：任务栏有羊驼图标，或命令行运行 ollama serve")
        return 1

    names = [m["name"] for m in tags.get("models", [])]
    for m in tags.get("models", []):
        caps = ",".join(m.get("capabilities", []))
        print(f"   {m['name']:<20} {m['size'] / 1024**3:6.2f} GB  能力: {caps}")
    if not names:
        print("   [失败] 一个模型都没有，先 ollama pull qwen2.5:7b")

    missing = [n for n in (CHAT_MODEL, EMBED_MODEL) if not any(n in x for x in names)]
    if missing:
        print(f"   [警告] 缺模型: {missing}，可用 ollama pull 补")

    print()
    print("=" * 56)
    print("2) 对话模型（/api/chat）")
    print("=" * 56)
    t0 = time.time()
    try:
        r = post("/api/chat", {
            "model": CHAT_MODEL,
            "messages": [{"role": "user", "content": "用一句话介绍你自己"}],
            "stream": False,
            "options": {"num_predict": 80},
        })
        print("   回答：" + r["message"]["content"].strip()[:200])
        print(f"   耗时：{time.time() - t0:.2f}s")
    except Exception as e:
        print(f"   [失败] {e}")
        return 1

    print()
    print("=" * 56)
    print("3) 向量模型（/api/embed）")
    print("=" * 56)
    t0 = time.time()
    try:
        r = post("/api/embed", {"model": EMBED_MODEL, "input": "咸阳师范学院有哪些专业"})
        vec = r["embeddings"][0]
        print(f"   维度：{len(vec)}  （pgvector 表里应为 1024，对不上就建库失败）")
        print(f"   前 5 维：{[round(x, 4) for x in vec[:5]]}")
        print(f"   耗时：{time.time() - t0:.2f}s")
        import math
        print(f"   模长：{math.sqrt(sum(x * x for x in vec)):.3f}  （应接近 1，说明已归一化）")
    except Exception as e:
        print(f"   [失败] {e}")
        return 1

    print()
    print("=" * 56)
    print("全部通过。项目 application.yml 里配的就是这两个模型名。")
    print("=" * 56)
    return 0


if __name__ == "__main__":
    sys.exit(main())
