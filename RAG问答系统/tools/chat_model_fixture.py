"""抓一组「同题同上下文」的生成对比素材。

为什么要固定上下文：
    直接换模型重启后端跑同一批问题，答案差异里混着检索差异——bge-m3 的向量
    本身就有一两个名次的抖动（实测同配置重跑 120 题有 21 题 top3 不同）。
    要判"哪个模型生成得更好"，必须把检索这一层钉死：同一批 sources、同一段
    context、同一份 system prompt，只换模型。

产出：tools/_chat_fixture.json，每条含 question / context / sourceCount / 基准答案。
"""

import json
import sys
import urllib.request

BASE = "http://127.0.0.1:8080"

# 六个问题，各压一种能力：数字 / 流程材料 / 条件 / 时限 / 计数 / 拒答。
# 计数题（5）是 7B 最容易翻车的一类——system prompt 里专门写了「逐个编号再数总数」，
# 小模型往往直接给个数字了事。
QUESTIONS = [
    ("N1", "国家奖学金多少钱"),
    ("N2", "补办学生证需要什么材料"),
    ("N3", "转专业需要什么条件"),
    ("N4", "图书馆的书能借多久"),
    ("N5", "学校一共有多少栋学生公寓"),
    ("N6", "学校有没有天文观测台"),
]


def post(url, payload, token=None, timeout=300):
    request = urllib.request.Request(url, data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8"))


def login():
    data = post(BASE + "/api/auth/login", {"username": "admin", "password": "123456"})
    return data["data"]["token"]


def build_context(sources):
    """与 RagServiceImpl 的拼装保持一致：编号 + 发布年份 + 标题 + 正文。"""
    blocks = []
    for index, source in enumerate(sources):
        year = "" if source.get("publishYear") is None else str(source["publishYear"]) + "年，"
        blocks.append("[%d]（%s标题：%s）\n%s" % (
            index + 1, year, source.get("documentName"), source.get("content") or ""))
    return "\n\n".join(blocks)


def main():
    token = login()
    fixture = []
    for qid, question in QUESTIONS:
        print("…", question, flush=True)
        data = post(BASE + "/api/chat/ask", {"question": question}, token)
        payload = data.get("data") or {}
        sources = payload.get("sources") or []
        fixture.append({
            "qid": qid,
            "question": question,
            "sourceCount": len(sources),
            "context": build_context(sources),
            "baselineAnswer": payload.get("answer") or "",
        })
        print("   sources=%d baseline=%d字" % (len(sources), len(payload.get("answer") or "")), flush=True)

    with open("tools/_chat_fixture.json", "w", encoding="utf-8") as handle:
        json.dump(fixture, handle, ensure_ascii=False, indent=1)
    print("written tools/_chat_fixture.json")


if __name__ == "__main__":
    sys.exit(main())
