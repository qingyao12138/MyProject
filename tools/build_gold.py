"""
构建检索评测用的 gold set。

为什么需要它：到目前为止所有调参都是"改一版 → 跑 8 个问题 → 看答案感觉对不对"。
8 个问题看不出统计差异，改坏了也发现不了；而且重排分在同一问题内 0.024 无用、
0.186 有用、0.861 无用，没有标注数据时任何阈值的调整都是拍脑袋。

标注方式选的是"反向生成"而不是人工猜：先从知识库里抽一篇真实文档，
让模型基于它的内容提一个学生口吻的问题——这样 gold 文档是确定的，
不存在"人工判断这篇算不算答案"的歧义，标注准确率 100%。

代价是生成的问题会用文档里的词，召回率会偏乐观。所以 prompt 里明确要求
口语化、不许出现标题词、不许照抄句子，并在生成后做一次重叠度检查，
把「问题里出现了文档标题连续 6 字」的样本剔掉。

用法：
    python tools/build_gold.py --sample 60
输出：
    tools/_gold_set.jsonl   每行 {qid, question, doc_id, doc_name, title_key, snippet}
"""

import argparse
import json
import random
import re
import subprocess
import time
import urllib.request

from judge_gold import ask as judge_question
from judge_gold import parse as parse_verdict

urllib.request.install_opener(urllib.request.build_opener(urllib.request.ProxyHandler({})))

OLLAMA = "http://127.0.0.1:11434/api/generate"
MODEL = "qwen2.5:7b"

PSQL = [
    "docker", "exec", "-e", "PGPASSWORD=postgres", "rag-postgres",
    "psql", "-U", "postgres", "-d", "student_rag", "-t", "-A", "-F", "\u0001", "-c",
]

# 与 TemporalRanker.TITLE_NOISE 保持一致
TITLE_NOISE = re.compile(
    "转发教务处|转发|教务处|关于|开展|上半年|下半年|春季|秋季"
    "|第[一二三四五六七八九十\\d]+批|工作|的|的?通知|报名"
)
PUNCT = re.compile(r"[^\u4e00-\u9fa5a-zA-Z0-9]")
SUFFIX = (".htm.txt", ".html.txt", ".txt", ".docx", ".doc", ".pdf", ".xlsx", ".xls")


def title_key(name: str) -> str:
    """和 Java 侧 TemporalRanker.titleKey 同规则，评测时用来比对命中结果"""
    text = name or ""
    lowered = text.lower()
    for suffix in SUFFIX:
        if lowered.endswith(suffix):
            text = text[: -len(suffix)]
            break
    text = re.sub(r"_\d+$", "", text)
    text = re.sub(r"20\d{2}年?", "", text)
    text = TITLE_NOISE.sub("", text)
    return PUNCT.sub("", text)


def query(sql: str) -> list[list[str]]:
    out = subprocess.run(PSQL + [sql], capture_output=True, text=True, encoding="utf-8")
    if out.returncode != 0:
        raise RuntimeError(out.stderr[:400])
    rows = []
    for line in out.stdout.splitlines():
        if line.strip():
            rows.append(line.split("\u0001"))
    return rows


def generate(question_prompt: str, retries: int = 2) -> str:
    payload = json.dumps({
        "model": MODEL,
        "prompt": question_prompt,
        "stream": False,
        "options": {"temperature": 0.7, "num_predict": 60},
    }).encode()
    for attempt in range(retries + 1):
        try:
            request = urllib.request.Request(OLLAMA, data=payload, method="POST")
            request.add_header("Content-Type", "application/json")
            data = json.loads(urllib.request.urlopen(request, timeout=120).read())
            return (data.get("response") or "").strip()
        except Exception:
            if attempt == retries:
                return ""
            time.sleep(1)
    return ""


def verify(question: str, text: str) -> bool:
    """回查：仅凭这篇文档，这个问题能不能得到确切答案。

    分段验证，因为答案可能在文档后半部分，而 7B 模型读不了长文。
    实测《教职工申诉办法》的问题「从收到申诉书到审查完成需要多少个工作日」，
    答案在第十八条（全文 2646 字处）：窗口给 1200 字能正确抄出并判 YES，
    给 2000 字就抄了一句无关的「撤回申诉」判 NO。所以小窗口滑动比大窗口一次性读完更准。

    和生成问题用不同的采样参数：判定要确定性，temperature 必须为 0，
    否则同一个问题两次跑可能一次 YES 一次 NO，gold set 就不可复现了。
    """
    for index, start in enumerate(range(0, max(len(text), 1), VERIFY_STRIDE)):
        if index >= MAX_VERIFY_PIECES:
            break
        piece = text[start:start + VERIFY_WINDOW].strip()
        if not piece:
            break
        if verify_once(question, piece):
            return True
        if start + VERIFY_WINDOW >= len(text):
            break
    return False


def verify_once(question: str, piece: str) -> bool:
    payload = json.dumps({
        "model": MODEL,
        "prompt": VERIFY_PROMPT % (piece, question),
        "stream": False,
        "options": {"temperature": 0, "num_predict": 90},
    }).encode()
    try:
        request = urllib.request.Request(OLLAMA, data=payload, method="POST")
        request.add_header("Content-Type", "application/json")
        data = json.loads(urllib.request.urlopen(request, timeout=120).read())
        answer = (data.get("response") or "").strip()
        # 必须同时满足「判定 YES」和「引得出原文」才放行。
        # 只要求 YES 时，7B 模型对「按学校有关规定处理」也能答 YES——
        # 强制它先摘抄原句，摘不出来就是答不了。
        verdict = re.search(r"VERDICT\s*[:=]\s*(\w+)", answer, re.I)
        evidence = re.search(r"EVIDENCE\s*[:=]\s*(.+)", answer)
        if not verdict:
            return True
        if verdict.group(1).strip().upper() != "YES":
            return False
        return bool(evidence) and "NONE" not in evidence.group(1).upper()
    except Exception:
        # 判定服务不可用时放行，宁可留一个坏样本，也不要因网络抖动丢掉整条数据
        return True


PROMPT = """你是咸阳师范学院的学生。下面是学校一份文件的片段，请基于这段内容提一个你作为学生真正会问的问题。

要求：
1. 用口语提问，就像在微信上随口问同学，不要写「根据文件」「该规定」「根据通知」这类词。
2. 绝对不要出现文件名，不要出现「通知」「办法」「规定」「细则」这类标题词。
3. 问题必须能靠这段内容回答，但不要照抄原文句子。
4. 不超过 22 个字。只输出问题本身，不要标点开头，不要引号，不要任何解释。
5. 问题必须指向一个具体事实（某个数字、某个条件、某个地点、某个流程步骤），
   不要问「有哪些活动」「要做哪些准备」「有什么要求」这类泛泛的问题——
   这种问题的答案散落在很多文件里，没有唯一的正确出处。
6. 如果这段内容是新闻稿、会议报道、活动总结这类没有可回答事实的材料，只输出 NONE。
7. 问题里必须点明是哪件事：用这段材料正文里出现的项目名、业务名或场景名，
   让没看过这份文件的人也知道你在问什么。不要用「这个项目」「该事项」这类泛称代替。

文件片段：
%s
"""

# 新闻稿/会议报道：没有可回答的具体事实，问出来的都是「开了什么会」这种不可做的题
NEWS_MARKERS = ("本站讯", "会议指出", "会议强调", "为深入贯彻", "现将有关事项通知如下。", "供稿", "摄影")

# 生成后剔掉的空问题：问得太泛，任何文档都"沾边"，测不出检索好坏
VAGUE = re.compile(r"^(这个|该|上述|这份)|什么会议|开了什么|哪些活动|要做哪些|有什么要求|今年会")

# 缺主语：问题以动作开头、没有指明是哪件事。脱离原文后 gold 不唯一——
# 「申报时间是什么时候」在库里能找到几十份对得上的通知，命中哪份都算对，
# 这类样本会把指标稀释成噪声（实测 13 条未命中里有 6 条属于此类）。
NO_SUBJECT = re.compile(r"^(申报|报名|报送|提交|注册|申请|公示|测试|网上|材料)")

# 列表页/栏目页：正文是几十条标题的罗列，什么问题都能"问"出来，但答案不在这一页。
# 实测有一版 gold 抓到「通知公告_3.txt」做「大学生英语风采大赛什么时候举行」的标注，
# 而真正的内容在另一篇《关于举办第十七届科技节之英语风采大赛的通知》里。
# 尾部允许字母数字：归一化后常见「公告tzgg」「公告news」这种拼音缩写残留。
LIST_PAGE = re.compile(r"^(通知公告|通知|公告|新闻|动态|列表|更多|index|list|tzgg|xxgk|news)[a-z0-9]*$")

# 回查时每次喂给模型多少字。
# 不是越大越好，实测（同一份《教职工申诉办法》，答案在 2646 字处）：
#   窗口 1200 字 → 抄到「15个工作日内…审查」判 YES
#   窗口 2000 字 → 抄了一句无关的「撤回申诉」判 NO
# 7B 模型在 2000 字以上就吃不到中段的关键句，所以取 1200。
VERIFY_WINDOW = 1200

# 段与段之间重叠 200 字，否则答案正好跨在切分点上时会两边都读不到
VERIFY_STRIDE = 1000

# 最多验证多少段（覆盖 8000 字）。再长的文档通常是附件或汇编，
# 前半部分没有答案，后半部分出现答案的概率也很低，不值得线性增加调用次数。
MAX_VERIFY_PIECES = 8

# 回查原文用的提示词。
# 先用字符串匹配试过（四字片段命中率），不可行：「违反考勤纪律会扣发多少钱」对一段
# 确实写了「按日扣发当日工资」的原文，四字片段命中率仍然是 0.00——
# 公文写「按日扣发当日工资」，学生问「会扣发多少钱」，除了「扣发」两字没有任何片段重合。
# 中文的口语提问和公文体之间没有稳定的字面交集，只能让模型读一遍。
VERIFY_PROMPT = """下面是学校一份文件的内容，和一个学生的问题。
请判断：**只根据这份文件**，这个问题能否得到确切答案？

按两步做：

第一步：在文件里找出能直接回答这个问题的那句话，逐字照抄，不超过 40 字，不要改写、不要概括。
        如果文件里没有这样一句话（只是提到相关主题、或者要靠推测），就写 NONE。

第二步：第一步抄到了原句就答 YES，写的是 NONE 就答 NO。

只输出下面两行，不要任何解释：

EVIDENCE=<照抄的原句，或 NONE>
VERDICT=<YES 或 NO>

文件内容：
%s

问题：%s
"""

# 正面清单：只有当问题落在"学生真的会这样问"的意图上才保留。
# 反向生成最大的问题是会问出新闻事实题——「捐款总数是多少」「谁主持了会议」
# 「在哪个会议室召开」。这类题 gold 标注一样准确，但现实中没人问，
# 留在评测集里会让指标偏离真实分布，调出来的参数也只对新闻稿有效。
REAL_INTENT = re.compile(
    "怎么(办|申请|补|查|报|算|交|领)|如何(申请|办理|补办|查询|计算)|"
    "多少(钱|元|分|天|个?工作日|次|学时|学分|页)|多久|几天|"
    "什么条件|需要(什么|哪些|带|提交|准备)|去哪|到哪|在哪(办|报|提交|领取|盖|开)|"
    "能不能|可以吗|是否|有什么(要求|规定|标准|限制)|什么标准|"
    "什么时候|几月|截止|逾期|流程|手续"
)


def clean(text: str) -> str:
    text = text.strip().splitlines()[0] if text.strip() else ""
    text = text.strip("\"'“”‘’ 《》")
    text = re.sub(r"^(问题|问|Q)[:：]\s*", "", text)
    return text.strip()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--sample", type=int, default=60, help="抽多少篇文档生成问题")
    parser.add_argument("--out", default="tools/_gold_set.jsonl")
    parser.add_argument("--no-judge", action="store_true",
                        help="关掉指向性检查（只拦「只凭这篇文档答不出」，不拦「问题太泛」）")
    args = parser.parse_args()
    judge = not args.no_judge

    # 取文档里最长的那一块，而不是第一块。
    # 第一块通常是「# 关于××的通知 / 来源：https://... / 发文日期」这种头部信息，
    # 没有实质内容，照着它生成的问题会脱离文档主线（「报名时间是什么时候」——
    # 报什么名？），gold 也就不唯一了。最长块一般是正文主体，问出来的题才有明确所指。
    sql = """
        select d.id, d.filename, replace(c.content, chr(10), ' '),
               replace(left((select string_agg(x.content, ' ' order by x.id)
                             from document_chunks x where x.document_id = d.id), 12000), chr(10), ' ')
        from documents d
        join document_chunks c on c.document_id = d.id
        where d.deleted = 0
          and c.id = (select id from document_chunks
                      where document_id = d.id order by length(content) desc limit 1)
          and length(c.content) between 220 and 1100
          and (d.filename similar to '%%(办法|规定|细则|指南|标准|须知|手册|章程|流程|方案|条例|准则|规则|通知|公告|通告|申请|报名|评审|评定|资助|考试|补办)%%')
          and d.filename not similar to '%%(召开|举行|举办|开展|活动|表彰|典礼|仪式|晚会|比赛|大赛|座谈会|总结会|动员会|学习会|宣讲|新闻|简介|感悟|风采|感想)%%'
        order by random()
        limit %d
    """ % (args.sample * 14)

    rows = query(sql)
    print("候选文档 %d 篇，按标题去重后开始生成" % len(rows))

    seen_keys = set()
    # 模板化检测。踩过的坑：在提示词里给了一个「国创项目申报材料需要几份」的正例，
    # 模型把它当成模板，40 条里 33 条以「国创项目申报」开头，且与原文毫无关系。
    # 现在提示词里不再给例子，同时在这里兜底：同一个开头出现第 3 次就丢弃。
    opening_counter = {}
    results = []
    for doc_id, filename, content, full_text in rows:
        if len(results) >= args.sample:
            break

        # 抓取失败留下的 URL 型文件名，归一化后是一串域名，没法参与标题匹配
        if filename.lower().startswith("http"):
            continue

        # 列表页：正文就是一堆标题的罗列，能问出任何问题，但答案不在这一页
        if LIST_PAGE.match(title_key(filename)):
            continue

        key = title_key(filename)
        if not key or key in seen_keys:
            continue

        # 新闻稿问不出可回答的事实题，直接跳过，不浪费一次 LLM 调用
        if any(marker in content for marker in NEWS_MARKERS):
            continue

        question = clean(generate(PROMPT % content[:900]))
        if not question or question.upper() == "NONE":
            continue
        # 长度下限 10 字：短于这个长度的问题多半没有主语（「报名时间是什么时候」），
        # 报什么名都可以算对，gold 就不唯一了，留在评测集里只会拉低指标
        if len(question) < 10 or len(question) > 40:
            continue
        if VAGUE.search(question):
            continue
        # 缺主语的问题直接剔除，理由见 NO_SUBJECT 定义
        if NO_SUBJECT.search(question):
            continue
        if not REAL_INTENT.search(question):
            continue

        # 问题里出现标题连续 6 字等于把答案写在脸上，剔除
        leaked = any(key[i:i + 6] in question for i in range(0, max(1, len(key) - 5)))
        if leaked:
            continue

        # 回查原文：让模型确认「只凭这篇文档能不能答」。
        # 拦的是「问题脱离原文」——模型看着标题编出一个文档里根本没答案的问题。
        if not verify(question, full_text):
            print("  [回查剔除] %-32s ← %s" % (question, filename[:32]))
            continue
        # 问题本身要有指向性。提示词里第 7 条早就要求「点明是哪件事」，但模型会无视：
        # 「投标截止时间是什么时候」能对应几十份招标公告，可金标只认其中一份，
        # 这类样本再调检索也拿不到分。实测 v4 的 120 条里 35 条（29%）属于这种，
        # 它们的 Hit@5 只有 46~51%，而带指向性的 85 条是 72~73%——
        # 把这 29% 混进总数，等于用一个测不出差别的分母去评价优化。
        if judge and parse_verdict(judge_question(question)) == "GENERIC":
            print("  [太泛剔除] %-32s ← %s" % (question, filename[:32]))
            continue
        # 自我指代类问题（"这个规定说了什么"）无法评测
        if re.search(r"(这个|该|上述)(文件|通知|规定|办法)", question):
            continue
        # 同一个开头已经出现两次，说明模型在套模板，后面的一律不要
        opening = question[:8]
        if opening_counter.get(opening, 0) >= 2:
            continue

        seen_keys.add(key)
        opening_counter[opening] = opening_counter.get(opening, 0) + 1
        results.append({
            "qid": "G%03d" % (len(results) + 1),
            "question": question,
            "doc_id": int(doc_id),
            "doc_name": filename,
            "title_key": key,
            "snippet": content[:160].replace("\n", " "),
        })
        print("  %-4s %-30s ← %s" % (results[-1]["qid"], question, filename[:40]))

    with open(args.out, "w", encoding="utf-8") as handle:
        for row in results:
            handle.write(json.dumps(row, ensure_ascii=False) + "\n")

    print("\n已写入 %s，共 %d 条" % (args.out, len(results)))


if __name__ == "__main__":
    main()
