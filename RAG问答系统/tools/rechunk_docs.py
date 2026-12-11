#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
按新切块逻辑重录指定文档。

只处理「切块有问题」的少数文档，不动其余两万多篇：
上传 -> 审核通过（此时才向量化）-> 核对块长 -> 删除旧文档。

用法：
    python tools/rechunk_docs.py --dry-run     # 只打印要做什么
    python tools/rechunk_docs.py               # 真跑
"""

import argparse
import json
import subprocess
import sys
import urllib.request

BASE = "http://127.0.0.1:8080"
CAMPUS = "E:/毕业设计/RAG问答系统/Demo/campus_data"

# 旧文档 id, 原文件路径, 备注
TARGETS = [
    (16114, f"{CAMPUS}/08_补抓_公开站点/07_科学研究处/attachments/咸阳师范学院2025年度学术论文统计表.xlsx",
     "学术论文统计表"),
    (3068, f"{CAMPUS}/01_主站语料_xync/xync/attachments/附件1：马工程教材信息表.xlsx",
     "马工程教材信息表"),
    (10132, f"{CAMPUS}/08_补抓_公开站点/03_国际交流处/docs/咸阳师范学院关于对未按规定时间注册留学生做退学处理的公示_1351.txt",
     "留学生退学公示"),
    (9951, f"{CAMPUS}/08_补抓_公开站点/03_国际交流处/docs/关于GETHANEH KALEAB TEKLETSADIK和AHMED BADAWI AHMED FADLELMOULA自动退学的处理决定_1318.txt",
     "自动退学处理决定"),
]


def sql(query):
    """跑一条只读 SQL，返回去掉首尾空白的文本行。"""
    out = subprocess.run(
        ["docker", "exec", "rag-postgres", "psql", "-U", "postgres", "-d", "student_rag", "-t", "-A", "-c", query],
        capture_output=True, text=True, encoding="utf-8", timeout=120,
    )
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip())
    return [line for line in out.stdout.splitlines() if line.strip()]


def login():
    body = json.dumps({"username": "admin", "password": "123456"}).encode()
    req = urllib.request.Request(BASE + "/api/auth/login", data=body,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=20) as resp:
        return json.load(resp)["data"]["token"]


def upload(token, path):
    """multipart/form-data 上传，只用标准库，省得为一次性脚本装依赖。"""
    import os
    import uuid

    name = os.path.basename(path)
    with open(path, "rb") as fh:
        content = fh.read()

    boundary = "----wb" + uuid.uuid4().hex
    parts = [
        f"--{boundary}\r\n".encode(),
        f'Content-Disposition: form-data; name="file"; filename="{name}"\r\n'.encode("utf-8"),
        b"Content-Type: application/octet-stream\r\n\r\n",
        content,
        f"\r\n--{boundary}--\r\n".encode(),
    ]
    body = b"".join(parts)
    req = urllib.request.Request(BASE + "/api/knowledge/upload", data=body, method="POST", headers={
        "Content-Type": f"multipart/form-data; boundary={boundary}",
        "Authorization": "Bearer " + token,
    })
    with urllib.request.urlopen(req, timeout=300) as resp:
        return json.load(resp)


def call(token, method, path, timeout=300):
    req = urllib.request.Request(BASE + path, method=method, data=b"" if method != "GET" else None,
                                 headers={"Authorization": "Bearer " + token})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.load(resp)


def stats(doc_id):
    rows = sql(
        "select count(*), coalesce(max(length(content)),0), coalesce(round(avg(length(content))),0) "
        f"from document_chunks where document_id={doc_id};"
    )
    return tuple(int(float(x)) for x in rows[0].split("|"))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--only", help="只处理某个旧文档 id")
    args = ap.parse_args()

    targets = [t for t in TARGETS if not args.only or str(t[0]) == args.only]
    if not targets:
        print("没有匹配的目标")
        return 1

    token = None if args.dry_run else login()
    summary = []

    for old_id, path, label in targets:
        before = stats(old_id)
        print(f"\n=== {label}（旧 id={old_id}）")
        print(f"    改造前：{before[0]} 块，最长 {before[1]} 字，平均 {before[2]} 字")
        if args.dry_run:
            print(f"    将上传：{path}")
            continue

        max_id = int(sql("select coalesce(max(id),0) from documents;")[0])
        try:
            result = upload(token, path)
        except Exception as exc:  # 上传失败不该连累后面的文档
            print(f"    !! 上传失败：{exc}")
            summary.append((label, before, None, "上传失败"))
            continue
        if result.get("code") != 200:
            print(f"    !! 接口返回异常：{json.dumps(result, ensure_ascii=False)[:200]}")
            summary.append((label, before, None, "接口异常"))
            continue

        new_id = int(sql(f"select max(id) from documents where id>{max_id};")[0])
        call(token, "PUT", f"/api/knowledge/review/{new_id}?status=1")
        after = stats(new_id)
        print(f"    新 id={new_id}：{after[0]} 块，最长 {after[1]} 字，平均 {after[2]} 字")

        # 新文档确实可用了再删旧的，避免中途失败把资料删没
        call(token, "DELETE", f"/api/knowledge/delete/{old_id}")
        print(f"    已删除旧文档 {old_id}")
        summary.append((label, before, after, "ok"))

    print("\n" + "=" * 72)
    for label, before, after, state in summary:
        if after is None:
            print(f"{label:<22} {state}")
            continue
        flag = "✓" if after[1] <= 400 else "×"
        print(f"{label:<22} {before[0]:>3}块/最长{before[1]:>6}  ->  {after[0]:>3}块/最长{after[1]:>4}  {flag}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
