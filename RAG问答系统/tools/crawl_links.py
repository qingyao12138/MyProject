#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按「链接清单」定向抓取，而不是整站 BFS。

为什么单独写一个：`crawl_site.py` 是同域 BFS，它会跳过栏目首页、列表页
（这些页链接占比高、没有正文），而清单里恰好有一批「学校简介」「现任领导」
「信息公开」这种静态介绍页，被 BFS 当成导航页丢了。定向抓取把清单当输入，
逐条取，不判断要不要扩散。

输入是 Markdown 清单（Doubao 生成的两份），会自动解析：
  - 表格行：  | 名称 | 链接 |
  - 编号列表：1. **名称**\\n   https://...
  - 分级标题：# 第一级（★★★★★）... → 记到 tier 字段

输出与 crawl_site.py 完全一致（docs/、docs.jsonl、attachments.jsonl），
这样 `import_docs.py` 不用改就能吃。

用法：
  python tools/crawl_links.py --check-only          # 只探状态码，不落盘
  python tools/crawl_links.py --skip-existing       # 跳过已入库的 URL
  python tools/crawl_links.py --workers 3 --delay 0.5
"""
import argparse
import hashlib
import json
import os
import re
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
from urllib.error import HTTPError, URLError
from urllib.parse import urlparse
from urllib.request import Request, urlopen
from urllib.robotparser import RobotFileParser

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

# 复用整站爬虫的正文抽取器：它按「候选容器 + 链接占比择优」定位正文，
# 博达站群和静态介绍页都吃得下，重写一份只会引入不一致的分词/清洗规则。
_HERE = os.path.dirname(os.path.abspath(__file__))
_TOOL_DIR = os.path.join(_HERE, "..", "campus_data",
                         "06_采集工具与统计报告", "工具脚本")
sys.path.insert(0, os.path.abspath(_TOOL_DIR))
from crawl_site import (  # noqa: E402
    UA, PageParser, decode_html, is_attach_url, safe_name,
)

DEFAULT_MD = [
    r"C:\Users\27443\Doubao\chats\2026-10-28\new-chat\咸阳师范学院相关链接全汇总（按可信度排序）.md",
    r"C:\Users\27443\Doubao\chats\2026-10-28\new-chat\咸阳师范学院公开信息链接（按可信度排序）.md",
]

SITE_HOST = "xync.edu.cn"          # 允许的校内主域（含子域）
TIER_CHAR = {"一": "L1", "二": "L2", "三": "L3", "四": "L4", "五": "L5", "六": "L6"}

_robots = {}
_robots_lock = threading.Lock()


# ---------------------------------------------------------------- 清单解析
def parse_md(path):
    """从 Markdown 里抽 (tier, name, url)，保持文件内顺序。"""
    out = []
    tier = "L?"
    last_title = ""
    for raw in open(path, encoding="utf-8"):
        line = raw.rstrip("\n")
        s = line.strip()
        if not s:
            continue
        m = re.match(r"^#{1,3}\s*第([一二三四五六])级", s)
        if m:
            tier = TIER_CHAR[m.group(1)]
            last_title = ""
            continue
        if s.startswith("#"):
            continue
        urls = re.findall(r"https?://[^\s)\]|>，。；、]+", s)
        if not urls:
            # 记住最近一行「像标题」的文字，供下一行的裸 URL 使用
            t = re.sub(r"^\d+\.\s*", "", s).strip("* 　")
            if t and not t.startswith("|"):
                last_title = t
            continue
        if s.startswith("|"):
            cells = [c.strip() for c in s.strip("|").split("|")]
            name = cells[0] if len(cells) >= 2 else last_title
        else:
            name = last_title or urlparse(urls[0]).path
            last_title = ""
        for u in urls:
            out.append((tier, name.strip("* "), u.rstrip(".,；;、）)")))
    return out


def gather(md_paths):
    """两份清单有大量重叠，按 URL 去重，保留第一次出现（即更靠前的分级）。"""
    items, seen = [], {}
    for p in md_paths:
        for tier, name, url in parse_md(p):
            key = norm_key(url)
            if key in seen:
                # 同一 URL 在另一份清单里可能带了更完整的名称，补一下
                if name and not items[seen[key]][1]:
                    items[seen[key]] = (items[seen[key]][0], name, url)
                continue
            seen[key] = len(items)
            items.append((tier, name, url))
    return items


def norm_key(url):
    u = re.sub(r"^https?://", "", url.strip())
    return u.split("#")[0].rstrip("/").lower()


# ---------------------------------------------------------------- 已有语料索引
def existing_urls(campus_root):
    have = set()
    for root, _dirs, files in os.walk(campus_root):
        for f in files:
            if f != "docs.jsonl":
                continue
            p = os.path.join(root, f)
            try:
                for line in open(p, encoding="utf-8"):
                    try:
                        d = json.loads(line)
                    except Exception:
                        continue
                    u = d.get("url")
                    if u:
                        have.add(norm_key(u))
            except OSError:
                pass
    return have


# ---------------------------------------------------------------- 抓取
def robots_ok(url):
    """每个主机只解析一次 robots.txt；取不到就按允许处理（公开页面，限速已足够克制）。"""
    p = urlparse(url)
    host = p.netloc.lower()
    with _robots_lock:
        rp = _robots.get(host)
        if rp is None:
            rp = RobotFileParser()
            rp.set_url("%s://%s/robots.txt" % (p.scheme, host))
            try:
                rp.read()
            except Exception:
                rp = None            # 没有 robots.txt 或读不到 → 视为无限制
            _robots[host] = rp
    if rp is None:
        return True
    try:
        return rp.can_fetch(UA, url)
    except Exception:
        return True


def fetch(url, timeout=25, retries=2):
    """返回 (status, body_bytes, headers, err)。3xx 手动跟随一次。"""
    last = None
    for attempt in range(retries + 1):
        try:
            req = Request(url, headers={
                "User-Agent": UA,
                "Accept": "text/html,application/xhtml+xml,application/pdf,*/*;q=0.8",
                "Accept-Language": "zh-CN,zh;q=0.9",
                # 个别政府站按 Referer 判盗链，带上自家首页最稳
                "Referer": "%s://%s/" % (urlparse(url).scheme, urlparse(url).netloc),
            })
            with urlopen(req, timeout=timeout) as r:
                return r.status, r.read(), dict(r.headers), None
        except HTTPError as e:
            # 412/403 是反爬不是死链，不重试；其余 5xx 重试
            if e.code in (403, 404, 410, 412):
                return e.code, b"", {}, "HTTP %d" % e.code
            last = "HTTP %d" % e.code
        except (URLError, TimeoutError, OSError) as e:
            last = "%s: %s" % (type(e).__name__, e)
        time.sleep(1.2 * (attempt + 1))
    return 0, b"", {}, last or "unknown"


def _strip_div(html, cls_prefix):
    """按 class 前缀删掉整个 <div> 块（含嵌套）。

    正则做不了嵌套，这里数 <div 与 </div> 的深度来找配对的收尾标签。
    用途是去掉博达站群的「二级栏目导航」（class 以 ejlm 开头），
    它嵌在正文区内部，不去掉就会把 6 个栏目名混进正文。
    """
    pat = re.compile(r'<div[^>]*class="%s[^"]*"[^>]*>' % re.escape(cls_prefix), re.I)
    while True:
        m = pat.search(html)
        if not m:
            return html
        i, depth = m.end(), 1
        # 从开标签之后开始数，否则第一个 <div 会把自己再算一次，深度永远回不到 0
        for tag in re.finditer(r"<div\b|</div>", html[m.end():], re.I):
            depth += 1 if tag.group(0).lower().startswith("<div") else -1
            if depth == 0:
                i = m.end() + tag.end()
                break
        else:
            i = len(html)
        html = html[:m.start()] + html[i:]


_BLOCK_RE = re.compile(r"<(p|h1|h2|h3|h4|h5|h6|td|dd|dt|li)\b[^>]*>(.*?)</\1>", re.S | re.I)
_TAG_RE = re.compile(r"<[^>]+>")
_NOISE_RE = re.compile(r"版\s*权|I\s*C\s*P|地\s*址[:：]|邮\s*编|技术支持|友情链接|访问量|浏览次[数率]")
# 博达站群每页都有这两个注释，用它框定正文区，比按 class 猜稳
_MAIN_START = re.compile(r"<!--[^>]*主体\s*开\s*始[^>]*-->")
_MAIN_END = re.compile(r"<!--[^>]*主体\s*结\s*束[^>]*-->")


def _prose_fallback(html):
    """通用抽取器判为「导航页」时的兜底。

    博达站群的「现任领导」「机构设置」这类页面，正文全部包在 <a> 卡片里，
    通用规则按「链接文字占比」一票否决——但这恰恰是页面唯一的内容。
    这里改成按块标签取纯文本，再按顺序去重、剔页脚噪点、去掉面包屑与二级导航。
    阈值只卡 2 个汉字：学院名最短就是「体育学院」这种 4 字，卡 6 字会漏掉一半。
    """
    m1, m2 = _MAIN_START.search(html), _MAIN_END.search(html)
    body = html[m1.end():m2.start()] if (m1 and m2) else html
    body = _strip_div(body, "ejlm")
    body = re.sub(r"(?is)<(script|style|head|noscript)[^>]*>.*?</\1>", " ", body)
    out, seen = [], set()
    for m in _BLOCK_RE.finditer(body):
        t = _TAG_RE.sub(" ", m.group(2))
        t = re.sub(r"\s+", " ", t).strip()
        if len(re.findall(r"[\u4e00-\u9fa5]", t)) < 2:
            continue
        if _NOISE_RE.search(t) or t.startswith("当前位置"):
            continue
        if t in seen:
            continue
        seen.add(t)
        out.append(t)
    return "\n".join(out)


def slugify(name, url):
    base = safe_name(name or urlparse(url).path.rsplit("/", 1)[-1] or "untitled", limit=60)
    tail = hashlib.md5(url.encode("utf-8")).hexdigest()[:8]
    return "%s_%s" % (base, tail)


def handle_one(item, out_dir, delay):
    tier, name, url = item
    time.sleep(delay)
    started = time.time()

    if not robots_ok(url):
        return dict(tier=tier, name=name, url=url, status="robots",
                    chars=0, file="", note="robots.txt 禁止抓取")

    status, body, headers, err = fetch(url)
    rec = dict(tier=tier, name=name, url=url, status=status, chars=0,
               file="", note=err or "", elapsed_ms=int((time.time() - started) * 1000))
    if status != 200 or not body:
        return rec

    ctype = (headers.get("Content-Type") or "").lower()
    is_pdf = body[:5] == b"%PDF-" or ".pdf" in ctype
    is_bin = is_pdf or any(k in ctype for k in
                           ("officedocument", "msword", "excel", "zip", "octet-stream"))

    if is_bin or is_attach_url(url):
        ext = ".pdf" if is_pdf else os.path.splitext(urlparse(url).path)[1] or ".bin"
        adir = os.path.join(out_dir, "attachments")
        os.makedirs(adir, exist_ok=True)
        fn = slugify(name, url) + ext
        with open(os.path.join(adir, fn), "wb") as f:
            f.write(body)
        rec.update(status="attach", file="attachments/" + fn,
                   bytes=len(body), note="附件已下载，正文需另行解析")
        return rec

    html = decode_html(body, headers)
    p = PageParser()
    try:
        p.feed(html)
    except Exception as e:
        rec.update(status="parse-error", note=str(e))
        return rec

    text = p.content()
    title = p.title() or name
    if len(text) < 40:
        # 通用抽取落空：再用块级兜底捞一遍（现任领导 / 机构设置这类链接卡片页）
        alt = _prose_fallback(html)
        if len(alt) >= 120:
            text = alt
            rec["note"] = "兜底抽取（链接卡片页）"
    rec["title"] = title
    rec["chars"] = len(text)
    if len(text) < 40:
        # 纯导航页（首页/栏目首页）：清单里这类页留着只为记录，不进正文语料
        rec.update(status="index", note="正文过短（导航页），未入库")
        return rec

    ddir = os.path.join(out_dir, "docs")
    os.makedirs(ddir, exist_ok=True)
    fn = slugify(title, url) + ".txt"
    with open(os.path.join(ddir, fn), "w", encoding="utf-8") as f:
        f.write(text)
    rec.update(status="ok", file="docs/" + fn)
    return rec


def main():
    ap = argparse.ArgumentParser(description="按链接清单定向抓取")
    ap.add_argument("--md", nargs="*", default=DEFAULT_MD, help="清单 Markdown 路径")
    ap.add_argument("--out", default=os.path.join(_HERE, "..", "campus_data",
                                                  "09_权威链接补抓"))
    ap.add_argument("--campus-root", default=os.path.join(_HERE, "..", "campus_data"))
    ap.add_argument("--skip-existing", action="store_true", help="跳过已入库 URL")
    ap.add_argument("--check-only", action="store_true", help="只探测状态，不落盘")
    ap.add_argument("--workers", type=int, default=3)
    ap.add_argument("--delay", type=float, default=0.5, help="每请求间隔秒（礼貌抓取）")
    ap.add_argument("--only", default="", help="只抓 URL 含该子串的条目，调试用")
    args = ap.parse_args()

    out_dir = os.path.abspath(args.out)
    items = gather([os.path.abspath(p) for p in args.md])
    print("清单条目（去重后）：%d" % len(items))

    have = existing_urls(os.path.abspath(args.campus_root))
    if args.skip_existing:
        before = len(items)
        items = [it for it in items if norm_key(it[2]) not in have]
        print("跳过已入库 %d 条，剩余 %d 条" % (before - len(items), len(items)))
    if args.only:
        items = [it for it in items if args.only in it[2]]

    os.makedirs(out_dir, exist_ok=True)
    docs_jsonl = os.path.join(out_dir, "docs.jsonl")
    att_jsonl = os.path.join(out_dir, "attachments.jsonl")
    links_jsonl = os.path.join(out_dir, "links.jsonl")

    # 分批抓时（比如先抓一级、再补二级）后一次不能把前一次的清单冲掉，
    # 所以读旧文件进内存，按 URL 覆盖后统一落盘。
    prev = _load_by_url(docs_jsonl)
    prev_links = _load_by_url(links_jsonl)

    results = []
    lock = threading.Lock()
    done = 0
    with ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
        futs = {pool.submit(handle_one, it, out_dir, args.delay): it for it in items}
        for fut in as_completed(futs):
            try:
                rec = fut.result()
            except Exception as e:
                it = futs[fut]
                rec = dict(tier=it[0], name=it[1], url=it[2], status="error",
                           chars=0, file="", note="%s: %s" % (type(e).__name__, e))
            with lock:
                results.append(rec)
                done += 1
                flag = rec["status"]
                print("[%2d/%2d] %-10s %-58s %s" % (
                    done, len(items), flag, rec["url"][:58],
                    ("%d字" % rec["chars"]) if rec.get("chars") else rec.get("note", "")))

    if not args.check_only:
        prev_links.update({r["url"]: r for r in results})
        prev.update({r["url"]: _doc_record(r) for r in results if r["status"] == "ok"})
        _write_jsonl(links_jsonl, prev_links.values())
        _write_jsonl(docs_jsonl, prev.values())
        att = [_att_record(r) for r in results if r["status"] == "attach"]
        _write_jsonl(att_jsonl, att + _load_rows(att_jsonl))
        _dedupe_file(att_jsonl)

    _summary(results, out_dir, args.check_only)


def _load_by_url(path):
    out = {}
    for row in _load_rows(path):
        u = row.get("url")
        if u:
            out[u] = row
    return out


def _load_rows(path):
    rows = []
    if not os.path.exists(path):
        return rows
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if not line:
            continue
        try:
            rows.append(json.loads(line))
        except Exception:
            continue
    return rows


def _write_jsonl(path, rows):
    with open(path, "w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def _doc_record(rec):
    return {
        "url": rec["url"], "title": rec.get("title") or rec["name"],
        "file": rec["file"], "chars": rec["chars"],
        "fetched_at": time.strftime("%Y-%m-%d %H:%M:%S"),
        "tier": rec["tier"], "attachments": [],
    }


def _att_record(rec):
    return {
        "url": rec["url"], "file": rec["file"], "bytes": rec.get("bytes", 0),
        "referer": "", "fetched_at": time.strftime("%Y-%m-%d %H:%M:%S"),
        "tier": rec["tier"], "name": rec["name"],
    }


def _dedupe_file(path):
    rows, seen = [], set()
    for r in _load_rows(path):
        k = (r.get("url"), r.get("file"))
        if k in seen:
            continue
        seen.add(k)
        rows.append(r)
    _write_jsonl(path, rows)


def _summary(results, out_dir, check_only):
    from collections import Counter
    c = Counter(r["status"] for r in results)
    print("\n" + "=" * 62)
    print("结果分布：", dict(c))
    ok = [r for r in results if r["status"] == "ok"]
    if ok:
        print("正文入库 %d 篇，合计 %d 字" % (len(ok), sum(r["chars"] for r in ok)))
    bad = [r for r in results if r["status"] not in ("ok", "attach", "index")]
    if bad:
        print("\n失败的 %d 条：" % len(bad))
        for r in bad:
            print("  %-4s %-42s %s" % (r["status"], r["url"][:42], r.get("note", "")[:40]))
    print("\n输出目录：%s" % out_dir)


if __name__ == "__main__":
    main()
