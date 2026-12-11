"""全网检索：能在这台机器（8 GB 显存）部署的开源模型。

做法：对每一家厂商的关键词在 HF（走 hf-mirror 镜像）搜索 →
取带 GGUF 的仓库 → 读取全部 .gguf 文件大小 →
挑出「能进 6.5 GB 预算」的最小全功能档位。

只读元数据，不下载权重。
"""
import json
import os
import urllib.error
import urllib.parse
import urllib.request

MIRROR = "https://hf-mirror.com"
PROXY = os.environ.get("HTTPS_PROXY") or "http://127.0.0.1:59746"
OPENER = urllib.request.build_opener(
    urllib.request.ProxyHandler({"http": PROXY, "https": PROXY})
)

# 预算：权重文件上限。总显存 8188 MiB − 桌面 450 − bge-m3 658 − KV/CUDA 350 ≈ 6730 MiB
# 换算成十进制 GB 约 7.06 GB，留 0.5 GB 安全垫 → 卡 6.5 GB
BUDGET_GB = 6.5

# 量化档位优先级：能选到的最「值」的一档
PREFERRED = ["q4_k_m", "ud-q4_k_xl", "iq4_xs", "q4_k_s", "q4_0", "q3_k_l", "q3_k_m", "ud-q3_k_xl"]

CANDIDATES = [
    # ── 国内 ──────────────────────────────────────────────
    ("Qwen3.5-9B", "阿里 Qwen3.5-9B"),
    ("Qwen3.5-4B", "阿里 Qwen3.5-4B"),
    ("Qwen3-8B", "阿里 Qwen3-8B"),
    ("Qwen2.5-7B-Instruct", "阿里 Qwen2.5-7B"),
    ("GLM-4-9B-0414", "智谱 GLM-4-9B-0414"),
    ("GLM-4-9B-Chat", "智谱 GLM-4-9B-Chat"),
    ("InternLM3-8B", "上海AI Lab InternLM3-8B"),
    ("MiniCPM4-8B", "面壁 MiniCPM4-8B"),
    ("DeepSeek-R1-Distill-Qwen-7B", "深度求索 R1-Distill-Qwen-7B"),
    ("DeepSeek-R1-0528-Qwen3-8B", "深度求索 R1-0528-Qwen3-8B"),
    ("Yi-1.5-9B-Chat", "零一万物 Yi-1.5-9B"),
    ("Hunyuan-7B-Instruct", "腾讯混元 7B"),
    ("Skywork-13B", "昆仑万维 Skywork-13B"),
    ("XVERSE-9B-Chat", "元象 XVERSE-9B"),
    ("TeleChat-7B", "中国电信 TeleChat-7B"),
    ("ERNIE-4.5-", "百度 ERNIE-4.5"),
    # ── 国外 ──────────────────────────────────────────────
    ("gemma-4-12b-it", "Google Gemma-4-12B"),
    ("gemma-3-12b-it", "Google Gemma-3-12B"),
    ("gemma-4-E4B", "Google Gemma-4-E4B"),
    ("granite-4.1-8b", "IBM Granite-4.1-8B"),
    ("Llama-3.1-8B-Instruct", "Meta Llama-3.1-8B"),
    ("Ministral-3", "Mistral Ministral-3"),
    ("Phi-4-mini-instruct", "微软 Phi-4-mini-3.8B"),
    ("Nemotron-Nano-9B", "NVIDIA Nemotron-Nano-9B"),
    ("OLMo-3-7B", "AI2 OLMo-3-7B"),
    ("Falcon3-10B", "TII Falcon3-10B"),
    ("EXAONE-4.0-8B", "LG EXAONE-4.0-8B"),
    ("aya-expanse-8b", "Cohere Aya-Expanse-8B"),
    ("Jais-2-8B", "G42 Jais-2-8B"),
]


def get_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": "survey/1.0"})
    with OPENER.open(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def search_gguf_repos(keyword, limit=20):
    """搜 HF 上带 GGUF 的仓库，按下载量排序（HF 默认）"""
    try:
        res = get_json(f"{MIRROR}/api/models?search={urllib.parse.quote(keyword)}&limit={limit}")
    except Exception:
        return []
    return [r["modelId"] for r in res
            if "gguf" in r["modelId"].lower() or any(
                "gguf" in s.lower() for s in (r.get("tags") or []))]


def gguf_sizes(repo):
    try:
        tree = get_json(f"{MIRROR}/api/models/{repo}/tree/main?recursive=true")
    except urllib.error.HTTPError as e:
        return None, f"HTTP {e.code}"
    except Exception as e:
        return None, str(e)[:40]
    if not isinstance(tree, list):
        return None, "bad payload"
    out = [(os.path.basename(i["path"]), (i.get("size") or 0) / 1e9)
           for i in tree if i.get("path", "").lower().endswith(".gguf")]
    # 排除 mmproj（视觉投影层）等辅助文件
    out = [(n, s) for n, s in out if "mmproj" not in n.lower() and s > 0.5]
    return out, None


def pick_best(files):
    """在预算内挑最优档位；都超预算则返回最小的一档（标记为超预算）"""
    named = {n.lower(): (n, s) for n, s in files}
    for key in PREFERRED:
        for low, (name, size) in named.items():
            if key in low and size <= BUDGET_GB:
                return name, size, True
    smallest = min(files, key=lambda x: x[1])
    return smallest[0], smallest[1], smallest[1] <= BUDGET_GB


def main():
    rows = []
    for keyword, label in CANDIDATES:
        repos = search_gguf_repos(keyword)
        if not repos:
            rows.append((label, "—", "无 GGUF 仓库", 0, None))
            print(f"· {label}: 未找到 GGUF 仓库")
            continue
        best = None
        for repo in repos[:6]:
            files, err = gguf_sizes(repo)
            if not files:
                continue
            name, size, fits = pick_best(files)
            if best is None or (fits and not best[3]) or (fits == best[3] and size < best[2]):
                best = (repo, name, size, fits)
            if fits and size >= 4.0:
                break
        if best:
            repo, name, size, fits = best
            rows.append((label, repo, name, size, fits))
            flag = "✓" if fits else "✗ 超预算"
            print(f"· {label:26} {size:5.2f} GB {flag:9} {name}  [{repo}]")
        else:
            rows.append((label, "—", "GGUF 读取失败", 0, None))
            print(f"· {label}: GGUF 读取失败")

    ok = [r for r in rows if r[4] is True]
    print(f"\n能装进 {BUDGET_GB} GB 的：{len(ok)} / {len(rows)}")
    with open("target/model_survey.json", "w", encoding="utf-8") as fh:
        json.dump([{"label": a, "repo": b, "file": c, "gb": round(d, 2),
                    "fits": e} for a, b, c, d, e in rows], fh,
                  ensure_ascii=False, indent=2)
    print("明细已存 target/model_survey.json")


if __name__ == "__main__":
    main()
