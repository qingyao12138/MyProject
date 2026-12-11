"""同一批检索结果、同一份 system prompt，只换生成模型，比较输出。

为什么不用「换 fallback-model 重启后端再问」：
    那样每次要改 yml + 重启容器（20 秒起），而且答案差异里会混进检索抖动
    （bge-m3 的动态 batching 让同配置重跑都有 ±2 题的名次变化）。
    这里把 sources 冻结成 fixture（tools/_chat_fixture.json），检索这一层完全钉死，
    剩下的差异只能归因于模型本身。

用法：
    python tools/compare_chat_models.py qwen2.5:7b qwen3:8b glm4:9b
    python tools/compare_chat_models.py --show qwen3:8b     # 只看某个模型的完整回答
"""

import json
import sys
import time
import urllib.request

OLLAMA = "http://127.0.0.1:11434"
urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

# 与 RagServiceImpl.buildPrompt 的 systemPrompt 逐条对齐。数字参数（引用上限、段数、
# 今天是哪天）留成占位符，跑的时候填。
SYSTEM = """你是高校信息助手，专门回答学生关于校园事务的问题。
本系统服务的是咸阳师范学院：用户问「学校」「本校」时一律指咸阳师范学院。
资料里出现的其他学校（国内高校、国外高校、合作交流院校）只是本校的交流对象或无关信息，
它们的宿舍、收费、专业、校园设施等信息绝不能用来回答关于「学校」的问题；
只有用户明确点名某所学校时，才允许使用该学校的资料作答。
请严格依据下面提供的资料作答，要求：
1. 回答准确、简洁、有条理，先给结论再给细节；
2. 资料中有办理步骤、材料、地点、联系方式时，请分条列出；
3. 结合对话历史理解"它""这个""那还需要什么"之类的指代；
4. 答案常常不是某一句现成的话，而是散在资料里，需要你自己读出来：
   a. 问"有多少/哪些/多大规模"时，先在资料里找名单、清单、分项统计，自己数一数、
      加一加再作答。例如资料分标段列出了各公寓楼，就应数出总楼数并逐栋列出；
      清点数量必须逐个列出名称后再数总数，区分"标段数"和"楼栋数"这类不同单位；
      点数时给每一项编号（1. 2. 3. …），数到几总数就是几，编号不许跳号、不许重复；
      数不清楚或有重叠时，用"至少X栋"的说法，不要给出虚假的精确数；
   b. 允许对资料做归纳、换算、对比和简单计算，答案要写明依据（"据2020年招标公告，…共X栋"）；
   c. 推断出的结论必须完全来自资料内容，只是换了说法或做了汇总，绝不引入资料之外的知识；
   d. 只有资料里连可用的间接信息都没有时，才说明无法回答并建议咨询部门。
5. 不要输出"根据资料"这类元描述，直接给答案；
6. 每句涉及具体数字、金额、时限、地点、部门的话，在句末标注来源编号，
   写法是方括号加数字，如 [1]。编号只能取 1 到 {n}（本次一共 {n} 段资料），
   不存在更高的编号；原文里的"第七条""第三章"是条款序号，不是引用编号，
   绝对不要写成方括号数字。
7. 今天是 {today}。每条资料的方括号后标了它的发布年份，请务必遵守时效规则：
   a. 报名时间、考试安排、招生计划、收费标准、申报截止日这类逐年变化的信息，
      一律采用年份最新的那条资料，并在答案里写明"（{year}年通知）"这类年份；
   b. 绝对不要把往年通知里的具体日期、金额直接当作今年的安排；
   c. 如果检索到的资料全部早于今年，先说明"目前只检索到 X 年的通知，最新安排可能尚未发布"，
      再依据它给出往年惯例，并提示以官方最新通知为准。
8. 若资料为空但「关于提问者的已知信息」能回答，就据此简短回答，且不要标注编号；
   两者都答不了时才说明无法回答。
9. 问题涉及多个对象或多项并列时（如"A、B、C 分别要什么材料"），必须逐项作答，
   不要只答检索到的那几项；某一项在资料里确实找不到时，
   单独用一句话说明缺哪一项，其余各项照常回答。

资料（方括号内是编号，共 {n} 段）：
{context}"""


def post(url, payload, timeout=600):
    request = urllib.request.Request(url, data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8"))


def build_prompt(item):
    import datetime
    today = datetime.date.today()
    system = SYSTEM.format(n=item["sourceCount"], today=today.isoformat(),
                           year=today.year, context=item["context"])
    return system


def ask(model, system, question):
    """返回 (answer, ttft_ms, total_ms, completion_tokens)。"""
    payload = {
        "model": model,
        "messages": [
            {"role": "system", "content": system},
            {"role": "user", "content": "问题：" + question},
        ],
        "stream": True,
        "think": False,          # qwen3 默认开思考，会对 RAG 制造 8~15 秒空转
        "options": {"temperature": 0.7, "num_ctx": 4096, "num_predict": 800},
    }
    request = urllib.request.Request(OLLAMA + "/api/chat",
                                     data=json.dumps(payload).encode("utf-8"), method="POST")
    request.add_header("Content-Type", "application/json")

    chunks = []
    first_at = None
    final = None
    start = time.time()
    with urllib.request.urlopen(request, timeout=900) as response:
        for line in response:
            line = line.strip()
            if not line:
                continue
            data = json.loads(line.decode("utf-8"))
            message = data.get("message") or {}
            piece = message.get("content") or ""
            if piece and first_at is None:
                first_at = time.time()
            if piece:
                chunks.append(piece)
            if data.get("done"):
                final = data
                break

    total = time.time() - start
    text = "".join(chunks).strip()
    count = (final or {}).get("eval_count") or 0
    return text, ((first_at or start) - start) * 1000, total * 1000, count


def main():
    argv = sys.argv[1:]
    show_only = None
    if argv and argv[0] == "--show":
        show_only = argv[1]
        argv = argv[2:]
    models = argv or ["qwen2.5:7b"]

    fixture = json.load(open("tools/_chat_fixture.json", encoding="utf-8"))

    if show_only:
        for item in fixture:
            text, ttft, total, count = ask(show_only, build_prompt(item), item["question"])
            print("=" * 70)
            print(item["qid"], item["question"],
                  "| ttft %.0fms  %.1fs  %d tok" % (ttft, total / 1000, count))
            print(text)
        return 0

    results = {}
    for model in models:
        print("\n#### " + model, flush=True)
        rows = []
        for item in fixture:
            try:
                text, ttft, total, count = ask(model, build_prompt(item), item["question"])
            except Exception as error:                       # 模型不存在或显存不足
                print("  %-4s 失败：%s" % (item["qid"], error), flush=True)
                continue
            rows.append({"qid": item["qid"], "question": item["question"],
                         "answer": text, "ttftMs": round(ttft), "totalMs": round(total),
                         "tokens": count})
            print("  %-4s %5.0fms 首字 %5.1fs 总 %3d tok %4d 字" %
                  (item["qid"], ttft, total / 1000, count, len(text)), flush=True)
        results[model] = rows

    with open("tools/_chat_compare.json", "w", encoding="utf-8") as handle:
        json.dump(results, handle, ensure_ascii=False, indent=1)

    print("\n\n===== 速度汇总 =====")
    print("%-16s %8s %8s %8s" % ("模型", "首字均值", "总时长均值", "速率"))
    for model, rows in results.items():
        if not rows:
            continue
        ttft = sum(r["ttftMs"] for r in rows) / len(rows)
        total = sum(r["totalMs"] for r in rows) / len(rows)
        tokens = sum(r["tokens"] for r in rows)
        seconds = sum(r["totalMs"] for r in rows) / 1000
        print("%-16s %7.0fms %7.1fs %7.1f tok/s" %
              (model, ttft, total / 1000, tokens / seconds if seconds else 0))
    return 0


if __name__ == "__main__":
    sys.exit(main())
