"""并发分段下载 GGUF。

为什么不用 ollama pull：
    ollama 走 registry.ollama.ai 的 CDN，实测 1.62 MB/s（5.2GB 要 55 分钟），
    而且这个网络下 blob 大文件还经常卡死（partial 一直 0 字节）。
    魔搭（ModelScope）国内直连 5.3 MB/s 起，分段并发还能再叠加。

用法：
    python tools/fetch_gguf.py Qwen/Qwen3-8B-GGUF Qwen3-8B-Q4_K_M.gguf
"""

import json
import os
import sys
import threading
import time
import urllib.parse
import urllib.request

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

API = "https://modelscope.cn/api/v1/models/%s/repo/files?Revision=master"
DL = "https://modelscope.cn/api/v1/models/%s/repo?Revision=master&FilePath=%s"

WORKERS = 8
OUT_DIR = "target/gguf"


def size_of(repo, filename):
    raw = urllib.request.urlopen(API % repo, timeout=30).read()
    for item in json.loads(raw)["Data"]["Files"]:
        if item["Name"] == filename:
            return item["Size"]
    raise SystemExit("仓库里没有 %s" % filename)


def grab(url, start, end, path, progress, lock):
    request = urllib.request.Request(url)
    request.add_header("Range", "bytes=%d-%d" % (start, end))
    with urllib.request.urlopen(request, timeout=120) as response:
        with open(path, "r+b") as handle:
            handle.seek(start)
            while True:
                block = response.read(1 << 18)
                if not block:
                    break
                handle.write(block)
                with lock:
                    progress[0] += len(block)


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    repo, filename = sys.argv[1], sys.argv[2]
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, filename)

    total = size_of(repo, filename)
    print("目标 %s  %.2f GB" % (filename, total / 1e9), flush=True)

    if os.path.exists(path) and os.path.getsize(path) == total:
        print("已完整存在，跳过")
        return 0

    # 先占位，分段线程各自 seek 写
    with open(path, "wb") as handle:
        handle.truncate(total)

    url = DL % (repo, urllib.parse.quote(filename))
    span = total // WORKERS
    progress = [0]
    lock = threading.Lock()
    threads = []
    started = time.time()

    for index in range(WORKERS):
        start = index * span
        end = total - 1 if index == WORKERS - 1 else start + span - 1
        thread = threading.Thread(target=grab, args=(url, start, end, path, progress, lock))
        thread.start()
        threads.append(thread)

    while any(t.is_alive() for t in threads):
        time.sleep(10)
        done = progress[0]
        rate = done / max(time.time() - started, 1) / 1e6
        left = (total - done) / max(rate * 1e6, 1) / 60
        print("  %5.1f%%  %6.0f MB  %5.1f MB/s  剩余约 %.0f 分钟"
              % (done / total * 100, done / 1e6, rate, left), flush=True)

    for thread in threads:
        thread.join()

    print("完成：%s  %.2f GB  用时 %.1f 分钟"
          % (path, os.path.getsize(path) / 1e9, (time.time() - started) / 60))
    return 0


if __name__ == "__main__":
    sys.exit(main())
