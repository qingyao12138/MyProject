"""实测：加载一个模型并做真实长度推理，采显存峰值。

为什么要这一步：
    模型文件大小 ≠ 显存占用。权重之外还有 KV cache（随上下文长度线性增长）
    和 CUDA 计算缓冲。8GB 显卡上这个差值能到 1~2GB，正好是"能不能跑 9B"的
    分水岭。直接用现有模型量一次，比按公式估更可靠。

用法：
    python tools/probe_vram.py qwen2.5:7b
"""

import json
import subprocess
import sys
import threading
import time
import urllib.request

OLLAMA = "http://127.0.0.1:11434"
urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

# 模拟真实 RAG 场景：system prompt + 三段资料，约 2000 字，对应线上 num-ctx 4096
FILLER = "咸阳师范学院学生手册规定，本科生在办理相关手续时须携带本人学生证与身份证，前往学生服务中心办理。" * 30

PROMPT = "以下是资料，请据此回答问题。\n\n" + FILLER + "\n\n问题：补办学生证需要什么材料？请分条列出。"


def vram():
    out = subprocess.run(
        ["nvidia-smi", "--query-gpu=memory.used,memory.free", "--format=csv,noheader,nounits"],
        capture_output=True, text=True).stdout.strip().splitlines()[0]
    used, free = [int(x) for x in out.split(",")]
    return used, free


def main():
    model = sys.argv[1] if len(sys.argv) > 1 else "qwen2.5:7b"
    base_used, base_free = vram()
    print("空载：已用 %d MiB / 空闲 %d MiB\n" % (base_used, base_free))

    peak = [base_used]
    stop = threading.Event()

    def watch():
        while not stop.is_set():
            used, _ = vram()
            peak[0] = max(peak[0], used)
            time.sleep(0.4)

    watcher = threading.Thread(target=watch, daemon=True)
    watcher.start()

    started = time.time()
    payload = {
        "model": model,
        "messages": [{"role": "user", "content": PROMPT}],
        "stream": False,
        "think": False,
        "options": {"num_ctx": 4096, "num_predict": 256, "temperature": 0.7},
    }
    request = urllib.request.Request(OLLAMA + "/api/chat",
                                     data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(request, timeout=600) as response:
        data = json.loads(response.read().decode("utf-8"))

    elapsed = time.time() - started
    stop.set()
    watcher.join(timeout=2)

    answer = (data.get("message") or {}).get("content") or ""
    prompt_tokens = data.get("prompt_eval_count") or 0
    gen_tokens = data.get("eval_count") or 0
    load_ms = (data.get("load_duration") or 0) / 1e6

    size_gb = None
    tags = json.loads(urllib.request.urlopen(OLLAMA + "/api/tags", timeout=10).read())
    for item in tags.get("models", []):
        if item["name"] == model:
            size_gb = item["size"] / 1e9

    print("模型        : %s（文件 %.2f GB）" % (model, size_gb or 0))
    print("首轮总耗时  : %.1f 秒（其中加载 %.1f 秒）" % (elapsed, load_ms / 1000))
    print("上下文      : %d token 输入 / %d token 输出" % (prompt_tokens, gen_tokens))
    print("显存峰值    : %d MiB（比空载多 %.2f GB）"
          % (peak[0], (peak[0] - base_used) / 1024))
    print("显存余量    : %d MiB" % (8188 - peak[0]))
    print("\n回答前 120 字：%s" % answer[:120].replace("\n", " "))
    return 0


if __name__ == "__main__":
    sys.exit(main())
