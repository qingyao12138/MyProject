#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 tools/browser_fetch/result.json 的抓取代回 links.jsonl / docs.jsonl。

按 url 合并（与 crawl_links.py 一致），已存在的 url 更新、不存在的追加，
docs.jsonl 额外补 fetched_at 字段。浏览器补抓的条目 note 含「浏览器补抓」便于溯源。
"""
import json, os, datetime

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                    '..', '..', 'campus_data', '09_权威链接补抓')
RESULT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'result.json')
LINKS = os.path.join(ROOT, 'links.jsonl')
DOCS = os.path.join(ROOT, 'docs.jsonl')


def load(path):
    if not os.path.exists(path):
        return []
    return [json.loads(l) for l in open(path, encoding='utf-8') if l.strip()]


def save(path, rows):
    # 去重：同一 url 只保留最后一条
    seen, out = {}, []
    for r in rows:
        seen[r.get('url')] = r
    for r in rows:
        if seen.get(r.get('url')) is r:
            out.append(r)
    with open(path, 'w', encoding='utf-8') as f:
        for r in out:
            f.write(json.dumps(r, ensure_ascii=False) + '\n')


def main():
    res = json.load(open(RESULT, encoding='utf-8'))
    links = load(LINKS)
    docs = load(DOCS)
    lby = {r.get('url'): r for r in links}
    dby = {r.get('url'): r for r in docs}
    now = datetime.datetime.now().strftime('%Y-%m-%d %H:%M:%S')

    n_ok = n_fail = 0
    for r in res:
        url = r['url']
        if r['status'] == 'ok':
            # 正文不足 100 字视为风控挑战页/空壳，不入库（保留原状态）
            if r.get('chars', 0) < 100:
                lr = lby.get(url, dict(tier=r.get('tier'), name=r.get('name'), url=url))
                lr.update(status='blocked', chars=0, file='',
                          note='正文不足，浏览器补抓放弃', elapsed_ms=r.get('elapsed_ms', 0),
                          title='')
                lby[url] = lr
                n_fail += 1
                continue
            # 更新 links
            lr = lby.get(url, dict(tier=r.get('tier'), name=r.get('name'), url=url))
            lr.update(status='ok', chars=r['chars'], file=r['file'],
                      note=r.get('note', ''), elapsed_ms=r.get('elapsed_ms', 0),
                      title=r.get('title', ''))
            lby[url] = lr
            # 更新 docs
            dr = dby.get(url, dict(url=url, tier=r.get('tier')))
            dr.update(title=r.get('title', ''), file=r['file'], chars=r['chars'],
                      fetched_at=now)
            dby[url] = dr
            n_ok += 1
        else:
            # 失败也回写状态，便于后续定位（阳光高考 412 / 设计学院空壳）
            lr = lby.get(url, dict(tier=r.get('tier'), name=r.get('name'), url=url))
            lr.update(status=r['status'], chars=0, file='',
                      note=r.get('note', ''), elapsed_ms=r.get('elapsed_ms', 0),
                      title=r.get('title', ''))
            lby[url] = lr
            n_fail += 1

    save(LINKS, list(lby.values()))
    save(DOCS, list(dby.values()))
    print(f'已合并：成功入库 {n_ok} 条，失败回写状态 {n_fail} 条')
    print(f'links.jsonl 现 {len(lby)} 条，docs.jsonl 现 {len(dby)} 条')


if __name__ == '__main__':
    main()
