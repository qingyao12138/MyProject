#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""P1-2：14 个覆盖不足学院的「核心信息页」定向补抓。

为什么单独写：`site_coverage.py` 体检出 8 个学院 0 条、6 个学院只有 1 条
（那 1 条是博达 VSBuilder 的空壳首页，正文 0 字）。整站 BFS 对这类站无效
——首页没内容、栏目靠 JS 拼、真实正文在 `xygk/xyjj.htm` 这种固定路径下。

做法（两步，不硬编码路径）：
  1. 抓首页，收集所有站内 `.htm` 链接及其锚文本；
  2. 按锚文本关键词打分（学院简介 10 分、专业设置 9 分…），每站取最高分的 8 个，
     抓正文落盘。这样各站模板不同也能自适应。

刻意**不抓**的两类：
  - 教授/副教授/讲师名单页（几百个姓名，几无句子，进库只是噪声）
  - 新闻/通知/活动列表（时效性强，且已被现有语料大量覆盖）

用法：
  python tools/college_fill.py --probe        # 只探测打分，不落盘
  python tools/college_fill.py                # 全量抓取
  python tools/college_fill.py --only wcy     # 只抓域名含 wcy 的
"""
import argparse
import json
import os
import re
import sys
import time
from urllib.parse import urljoin, urlparse

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from crawl_links import (  # noqa: E402
    _MAIN_END, _MAIN_START, _prose_fallback, decode_html, fetch, robots_ok,
    slugify,
)
from crawl_site import PageParser  # noqa: E402

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                       "..", "campus_data", "11_学院补抓")

# 14 个待补学院（覆盖率 <1%），首页候选按常见模板顺序探测
COLLEGES = [
    ("文学与传播学院", "wcy.xync.edu.cn"),
    ("马克思主义学院", "marx.xync.edu.cn"),
    ("体育学院", "tyx.xync.edu.cn"),
    ("美术学院", "ms.xync.edu.cn"),
    ("于右任书法学院", "yyrsfxy.xync.edu.cn"),
    ("音乐学院", "yyxy.xync.edu.cn"),
    ("设计学院", "design.xync.edu.cn"),
    ("秦都书院", "zyjs.xync.edu.cn"),
    ("数学与统计学院", "stxy.xync.edu.cn"),
    ("物理与电子工程学院", "wlydzgc.xync.edu.cn"),
    ("化学与化工学院", "chem.xync.edu.cn"),
    ("地理与环境学院", "zyhj.xync.edu.cn"),
    ("计算机学院", "jsjxy.xync.edu.cn"),
    ("教育科学学院", "jykxxy.xync.edu.cn"),
]

HOME_CANDIDATES = ["", "index.htm", "xysy.htm", "xysy1.htm", "sy.htm", "main.htm"]

# 锚文本 → (类别, 分值)。分值代表「这段文字对回答学生问题的价值」。
PAGE_HINTS = [
    (re.compile(r"学院简介|学院概况|学院介绍|学院概述|本院简介|基本情况"), "学院简介", 10),
    (re.compile(r"专业设置|专业介绍|专业建设|本科专业|开设专业|专业概况"), "专业设置", 9),
    # 刻意不含「教研室」：那类页面全是教师姓名表格，不是组织架构说明
    (re.compile(r"系部设置|系部介绍|组织机构|机构设置|内部机构"), "组织机构", 8),
    (re.compile(r"党政领导|现任领导|领导班子|学院领导|领导简介|现任班子"), "领导班子", 7),
    (re.compile(r"学科建设|重点学科|学科简介"), "学科建设", 6),
    (re.compile(r"历史沿革|发展历程|学院历史"), "历史沿革", 5),
    (re.compile(r"师资队伍|师资力量|师资概况|师资简介"), "师资概况", 4),
    (re.compile(r"联系我们|联系方式|联系我们|办公电话"), "联系方式", 3),
]

# 命中这些词直接排除（新闻、名单、下载等）
EXCLUDE = re.compile(
    r"新闻|动态|通知|公告|活动|图片|图集|视频|专题|党建|党群|学生工作|就业|招聘|"
    r"下载|链接|友情|书记信箱|院长信箱|留言|搜索|English|返回|更多|教授|副教授|"
    r"讲师|助教|博士|硕士生导师|获奖|论文|科研|项目|课程|实践|实习|考试|成绩"
)


def pick_home(host):
    """探测哪个路径是有效首页（有导航链接）。空壳首页链接数会少得可怜。"""
    best = None
    for suf in HOME_CANDIDATES:
        url = "https://%s/%s" % (host, suf)
        status, body, headers, err = fetch(url, timeout=20, retries=1)
        if status != 200 or not body:
            continue
        html = decode_html(body, headers)
        n = len(set(re.findall(r'href="([^"]+\.html?)"', html)))
        if best is None or n > best[2]:
            best = (url, html, n)
        if n >= 12:          # 链接够多，就是真首页，不必再试
            break
        time.sleep(0.6)
    return best


# 首页导航缺失时的补测路径（博达站群的约定俗成位置）。
# 于右任书法学院、秦都书院这类小院系，首页导航往往只有 1~2 个栏目露出，
# 但页面其实存在，只是没放进菜单。
FALLBACK_PATHS = [
    ("xygk/xyjj.htm", "学院简介", 10),
    ("xygk.htm", "学院概况", 10),
    ("xygk/xygk.htm", "学院概况", 10),
    ("xyjj.htm", "学院简介", 10),
    ("xygk/zysz.htm", "专业设置", 9),
    ("zyjs.htm", "专业建设", 9),
    ("xygk/zyjs.htm", "专业介绍", 9),
    ("bksjy/zysz.htm", "专业设置", 9),
    ("rcpy/zyszjj.htm", "专业设置", 9),
    ("xygk/zzjg.htm", "组织机构", 8),
    ("xygk/dzld.htm", "党政领导", 7),
    ("xygk/xrld.htm", "现任领导", 7),
    ("xygk/lsyg.htm", "历史沿革", 5),
]


def probe_fallbacks(host, base, existing):
    """首页导航不够时，补测固定路径。只补到 3 个目标为止，避免无谓请求。"""
    found = []
    for path, cat, pts in FALLBACK_PATHS:
        if len(existing) + len(found) >= 4:
            break
        url = urljoin(base, path)
        if url in existing:
            continue
        status, body, _h, _e = fetch(url, timeout=15, retries=0)
        if status == 200 and body and len(body) > 2500:
            found.append((url, (cat, pts, path.split("/")[-1])))
        time.sleep(0.5)
    return found


def collect_targets(html, base):
    """从首页 HTML 里按锚文本打分挑出要抓的信息页。"""
    host = urlparse(base).netloc
    scored = {}
    for m in re.finditer(r'<a[^>]+href=["\']([^"\']+)["\'][^>]*>(.*?)</a>',
                         html, re.S | re.I):
        href, raw = m.group(1), m.group(2)
        text = re.sub(r"<[^>]+>|\s+|&nbsp;", "", raw)
        if not text or len(text) > 16:
            continue
        if not re.search(r"\.html?$", href):
            continue
        url = urljoin(base, href)
        if urlparse(url).netloc != host:      # 只要本站
            continue
        if EXCLUDE.search(text):
            continue
        for pat, cat, pts in PAGE_HINTS:
            if pat.search(text):
                # 同一 URL 命中多个锚文本时取最高分
                if url not in scored or scored[url][1] < pts:
                    scored[url] = (cat, pts, text)
                break
    return sorted(scored.items(), key=lambda kv: -kv[1][1])


def extract(html):
    """先用通用抽取器，落空再走博达兜底（链接卡片页）。"""
    p = PageParser()
    try:
        p.feed(html)
    except Exception:
        pass
    text = p.content() or ""
    title = (p.title() or "").strip()
    note = ""
    if len(text) < 120:
        alt = _prose_fallback(html)
        if len(alt) > len(text):
            text, note = alt, "兜底抽取"
    return text, title, note


def looks_like_roster(text):
    """判断是不是「人名名单页」。

    师资队伍/教研室/教授这类页面，正文是几百个姓名 + 职称，几乎没有句子。
    进库后只会稀释检索：查「教师」命中一堆姓名，对回答毫无帮助。
    判据：汉字够多（>500）但句末标点极少（<5 个）。真介绍页一句话就十几个字带句号。
    """
    han = len(re.findall(r"[\u4e00-\u9fa5]", text))
    if han < 500:
        return False
    sentences = len(re.findall(r"[。！？；]", text))
    return sentences < 5


# 新闻/活动类标题：列表页里混着的这类文章不是「专业介绍」，
# 音乐学院的「专业建设」栏目全是毕业音乐会报道，不排除会把音乐会当专业抓进来。
_NEWS_TEXT = re.compile(
    r"会议|大会|活动|讲座|报告|音乐会|演出|展览|比赛|竞赛|表彰|培训|调研|交流|座谈|"
    r"招聘|毕业|开学|典礼|总结|动员|宣讲|参观|风采|喜报|捷报|通知|公告|公示|名单|《|"
    r"举办|召开|参加|获奖|开展|推进|研讨|学术|读书会|大练兵"
)

# 栏目名（不是条目）：博达站群的二级栏目在首页/列表页会以同目录短链出现，
# 「教学动态」「艺术实践」这类本身是列表页而不是专业页，抓了只是噪声。
_COLUMN_TEXT = re.compile(
    r"教学动态|教学成果|教学研究|艺术实践|视频专栏|资料下载|科研平台|科研成果|"
    r"科研获奖|科研项目|支部建设|党建动态|工会活动|学生管理|学工动态|中心简介|"
    r"实践中心|实验中心|下载中心|就业信息|招生信息|学院新闻|通知公告|^更多|"
    r"招生就业|实践教学|党团工作|教学管理|课程建设|培养方案|专业建设$|学科建设$"
)

# 目录页再往下一层时，只认真正像「专业介绍」的标题
_PRO_TEXT = re.compile(r"专业|简介|介绍")

# 导航菜单项：这些锚文本一定不是子条目，必须排除，
# 否则「专业介绍」列表页会把整个左侧菜单当成 20 个专业抓下来。
_NAV_TEXT = re.compile(
    r"^(学校|学院)?首页$|^学院概况$|^学院简介$|^学院介绍$|^机构设置$|^党政领导$|"
    r"^组织机构$|^师资队伍$|^专任教师$|^实验人员$|^行政人员$|^外聘教授$|^企业导师$|"
    r"^教学管理$|^教学研究$|^学术研究$|^科学研究$|^党建工作$|^学生工作$|^下载中心$|"
    r"^学院风采$|^校友风采$|^招生信息$|^就业信息$|^专业介绍$|^专业设置$|^专业建设$|"
    r"^教授$|^副教授$|^讲师$|^助教$|^正高$|^副高$|^中职$|^初职$|^返回$|^更多$|"
    r"上页|下页|尾页|^当前位置"
)


def child_links(html, page_url, host, want_info=True):
    """从列表页主体区提取「子条目」链接。

    博达的「专业介绍」页就是一张目录：主体区里除跨栏目导航（`../xx/yy.htm`），
    剩下的就是专业详情。两种链接形式都要认：
      - 同目录短链   `rcpy/wlx.htm`
      - 文章详情    `../info/1391/17911.htm`（博达文章统一在这条路径下）
    跨栏目导航（`../szdw/js.htm`）和菜单项一律丢掉。
    """
    m1, m2 = _MAIN_START.search(html), _MAIN_END.search(html)
    body = html[m1.end():m2.end()] if m1 else html
    out, seen = [], set()
    for m in re.finditer(r'<a[^>]+href=["\']([^"\']+)["\'][^>]*>(.*?)</a>',
                         body, re.S | re.I):
        href, raw = m.group(1), m.group(2)
        text = re.sub(r"<[^>]+>|\s+", "", raw)
        if not text or len(text) > 24 or not re.search(r"\.html?$", href):
            continue
        if _NAV_TEXT.search(text):
            continue
        # 博达的文章路径一律在站点根：`./info/1017/1476.htm` 写成相对路径，
        # 但按当前目录解析会 404（实测 /rcpy/info/... 不存在）。先认出这种形式。
        m_art = re.search(r"info/\d+/\d+\.html?$", href)
        if m_art:
            url = "%s://%s/%s" % (urlparse(page_url).scheme, host, m_art.group(0))
        else:
            url = urljoin(page_url, href)
        if urlparse(url).netloc != host or url in seen or url == page_url:
            continue
        is_article = bool(m_art)
        is_sibling = not (href.startswith(("../", "/", "http")) or "://" in href)
        if not (is_article or is_sibling):
            continue                      # 跨栏目导航，不是子条目
        seen.add(url)
        out.append((url, text))
    return out


def crawl_children(page_url, html, host, depth, delay, budget):
    """递归展开列表页下的真实条目。

    为什么要递归：物电的「物理学」链接指向的仍是一张目录（下有 3 篇专业简介），
    真正的培养目标在再下一层。但最多两层，否则会把整个站爬一遍。
    budget 是可变字典，跨层共享剩余配额，防止某个站失控。
    """
    if depth >= 2 or budget["left"] <= 0:
        return []
    out = []
    for kurl, ktext in child_links(html, page_url, host):
        if budget["left"] <= 0:
            break
        if kurl in budget["seen"] or _NEWS_TEXT.search(ktext):
            continue
        if _COLUMN_TEXT.search(ktext):
            continue
        # 第二层起只认「专业/简介/介绍」标题：目录页往下就是具体专业，
        # 再放宽会把整站文章都拉进来。
        if depth >= 1 and not _PRO_TEXT.search(ktext):
            continue
        budget["seen"].add(kurl)
        budget["left"] -= 1
        rec = fetch_page(kurl, delay)
        rec.update(category="专业详情", anchor=ktext)
        if rec["status"] != "ok":
            out.append(rec)
            continue
        kid_html = rec.pop("html", "")
        if rec["chars"] < 400 and kid_html:
            # 又是目录页：先把更深一层捞回来，再收自己
            deeper = crawl_children(kurl, kid_html, host, depth + 1, delay, budget)
            out.extend(deeper)
            rec["note"] = (rec.get("note") or "") + " 目录页"
        out.append(rec)
    return out


def fetch_page(url, delay):
    time.sleep(delay)
    if not robots_ok(url):
        return dict(url=url, status="robots", chars=0, file="", note="robots 禁止")
    status, body, headers, err = fetch(url, timeout=25, retries=1)
    if status != 200 or not body:
        return dict(url=url, status=status, chars=0, file="", note=err or "")
    html = decode_html(body, headers)
    text, title, note = extract(html)
    n = len(re.findall(r"[\u4e00-\u9fa5]", text))
    # 阈值定在 60：低于此的确实是空壳。但 80~150 字的多是「栏目目录页」，
    # 它们本身没内容、却是指向真正内容的入口，必须保留以便继续展开。
    # 入库前再按字数筛一次（见 README），抓取阶段不砍。
    if n < 60:
        return dict(url=url, status="index", chars=n, file="", note="正文过短")
    if looks_like_roster(text):
        return dict(url=url, status="roster", chars=n, file="",
                    note="名单页（无句子），不进语料")
    return dict(url=url, status="ok", chars=n, file="", note=note, title=title,
                text=text, html=html)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--probe", action="store_true", help="只探测不落盘")
    ap.add_argument("--only", default="", help="只抓域名含该串的站")
    ap.add_argument("--max-pages", type=int, default=8, help="每站最多抓几页")
    ap.add_argument("--max-children", type=int, default=16,
                    help="每个专业列表页最多展开几个子页")
    ap.add_argument("--delay", type=float, default=0.8)
    args = ap.parse_args()

    os.makedirs(OUT_DIR, exist_ok=True)
    docs_dir = os.path.join(OUT_DIR, "docs")
    os.makedirs(docs_dir, exist_ok=True)

    all_recs, all_links = [], []
    for name, host in COLLEGES:
        if args.only and args.only not in host:
            continue
        print("\n" + "=" * 66)
        print("%s  (%s)" % (name, host))
        home = pick_home(host)
        if not home:
            print("  !! 首页全部探测失败")
            continue
        base, html, nlink = home
        print("  首页: %s  (%d 个 .htm 链接)" % (base, nlink))
        targets = collect_targets(html, base)
        if len(targets) < 3:
            extra = probe_fallbacks(host, base, {u for u, _ in targets})
            if extra:
                print("  （首页导航不足 %d 个，补测固定路径得 %d 个）"
                      % (len(targets), len(extra)))
                targets += extra
                targets.sort(key=lambda kv: -kv[1][1])
        if not targets:
            print("  !! 首页无可用导航（疑空壳），跳过")
            continue
        picked = targets[:args.max_pages]
        for url, (cat, pts, text) in picked:
            print("   [%-8s %2d分] %-12s %s" % (cat, pts, text, url))
        if args.probe:
            continue

        for url, (cat, pts, text) in picked:
            rec = fetch_page(url, args.delay)
            rec.update(college=name, category=cat, score=pts, anchor=text)
            all_links.append(dict(
                tier="COL", name="%s-%s" % (name, text), url=url,
                status=rec["status"], chars=rec["chars"],
                file=rec.get("file", ""), note=rec.get("note", ""),
                title=rec.get("title", ""), host=host, category=cat,
            ))
            if rec["status"] != "ok":
                print("     - %-6s %s %s" % (rec["status"], "", url.split("/")[-1]))
                continue
            fn = slugify("%s_%s" % (name, rec.get("title") or text), url) + ".txt"
            with open(os.path.join(docs_dir, fn), "w", encoding="utf-8") as f:
                f.write(rec["text"])
            rec["file"] = "docs/" + fn
            all_recs.append(rec)
            print("     + %5d字  %s  -> %s" % (rec["chars"], cat, fn))

            # 列表页 -> 展开子页。专业介绍往往只是一张目录（正文 90 字），
            # 真正的「这个专业学什么、就业去向」全在子页里。学生问的正是后者。
            html = rec.pop("html", "")
            if cat == "专业设置" and rec["chars"] < 600 and html:
                budget = {"left": args.max_children, "seen": {url}}
                kids = crawl_children(url, html, host, 0, args.delay, budget)
                if kids:
                    print("       ↳ 展开 %d 个子页" % len(kids))
                for krec in kids:
                    all_links.append(dict(
                        tier="COL", name="%s-%s" % (name, krec.get("anchor", "")),
                        url=krec["url"], status=krec["status"],
                        chars=krec["chars"], file="", note=krec.get("note", ""),
                        title=krec.get("title", ""), host=host,
                        category="专业详情",
                    ))
                    if krec["status"] != "ok":
                        print("       - %-6s %s" % (krec["status"], krec.get("anchor", "")))
                        continue
                    kfn = slugify("%s_%s" % (name, krec.get("title") or krec.get("anchor")),
                                  krec["url"]) + ".txt"
                    with open(os.path.join(docs_dir, kfn), "w", encoding="utf-8") as f:
                        f.write(krec["text"])
                    krec["file"] = "docs/" + kfn
                    krec["college"], krec["category"] = name, "专业详情"
                    krec.pop("text", None)
                    krec.pop("anchor", None)
                    all_recs.append(krec)
                    print("       + %5d字  %s" % (krec["chars"], krec.get("title", "")[:28]))
            elif "text" in rec:
                del rec["text"]

    if args.probe:
        print("\n（--probe 模式，未落盘）")
        return

    stamp = time.strftime("%Y-%m-%d %H:%M:%S")
    with open(os.path.join(OUT_DIR, "docs.jsonl"), "w", encoding="utf-8") as f:
        for r in all_recs:
            f.write(json.dumps(dict(
                url=r["url"], title=r.get("title", ""), file=r["file"],
                chars=r["chars"], fetched_at=stamp, tier="COL",
                college=r["college"], category=r["category"],
            ), ensure_ascii=False) + "\n")
    with open(os.path.join(OUT_DIR, "links.jsonl"), "w", encoding="utf-8") as f:
        for r in all_links:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")

    print("\n" + "=" * 66)
    ok = [r for r in all_recs]
    print("成功 %d 篇 / 共探测 %d 个链接 / 合计 %d 字"
          % (len(ok), len(all_links), sum(r["chars"] for r in ok)))

    # 清理上一轮遗留、本轮不再收录的文件（典型是误抓的新闻稿）。
    # 只在本轮确实抓到东西时才做，避免抓取失败反过来删掉好文件。
    if all_recs:
        keep = {os.path.basename(r["file"]) for r in all_recs}
        stale = [f for f in os.listdir(docs_dir)
                 if f.endswith(".txt") and f not in keep]
        for f in stale:
            os.remove(os.path.join(docs_dir, f))
        if stale:
            print("清理上轮遗留 %d 个文件" % len(stale))
            for f in stale:
                print("   - %s" % f[:56])
    from collections import Counter
    c = Counter(r["college"] for r in ok)
    for name, _ in COLLEGES:
        if c.get(name):
            print("  %-12s %d 篇" % (name, c[name]))
    print("输出: %s" % os.path.abspath(OUT_DIR))


if __name__ == "__main__":
    main()
