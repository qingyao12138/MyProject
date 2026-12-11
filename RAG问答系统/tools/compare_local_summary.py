"""对比「云端模型摘要」与「本地 qwen2.5:7b 摘要」：同一批文档、同一份提示词。

用途：回答「本地 7B 能不能跑 LLM 摘要精化、跑出来什么效果」。
做法：库里 origin='llm' 的 333 篇是云端（deepseek-v4-1-flash）写的摘要，
       这里挑其中若干篇，用完全相同的提示词让本地模型再写一遍，逐条对照。

只读：不写库，只打印对照结果。
用法：
    python tools/compare_local_summary.py            # 默认 8 篇
    python tools/compare_local_summary.py 12
"""
import json
import re
import subprocess
import sys
import time
import urllib.request

OLLAMA = "http://localhost:11434"
MODEL = "qwen2.5:7b"
SAMPLE_CHARS = 1500

PROMPT = """你是高校知识库的文档摘要器。下面是一份资料的文件名与正文节选，
请写一段摘要，供检索系统判断「这份资料是不是在讲学生问的那件事」。

文件名：{title}
正文节选：{sample}

要求：
1. 第一句必须说清这份资料管什么事、对谁生效（例如「本文件规定了高职学生转专业的
   申请条件、办理流程与学籍处理办法」），不要写「本文」「该文档」这类空话。
2. 再用一到两句补充它实际包含的关键信息：时间、对象、条件、标准、地点，只写节选里有的，
   不要推测、不要评价重要性。
3. 总长 120~200 字，一段连续的文字，不要分点、不要小标题、不要换行。
4. 最后另起一行，输出「关键词：」加 4~8 个节选中出现过的名词，用空格分隔。

只输出摘要和关键词行，不要任何解释。
"""

CHAPTER_PREFIX = re.compile(r"^【[^】]{1,60}】")
KEYWORD_LINE = re.compile(r"关键词\s*[:：]")


def psql(sql):
    """借容器里的 psql 取数，避免给宿主机装 psycopg"""
    out = subprocess.run(
        ["docker", "exec", "-i", "rag-postgres", "psql", "-U", "postgres",
         "-d", "student_rag", "-tAF", "\t", "-c", sql],
        capture_output=True, text=True, encoding="utf-8")
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip())
    return [line.split("\t") for line in out.stdout.splitlines() if line.strip()]


def load(count):
    """挑校园类（学院/学生/规定）与通用类混搭，避免样本全是同一体裁"""
    rows = psql(f"""
        select s.document_id, d.filename, replace(s.summary, E'\\n', ' ')
        from document_summaries s join documents d on d.id = s.document_id
        where s.origin = 'llm'
          and (d.filename like '%学院%' or d.filename like '%学生%' or d.filename like '%规定%'
               or d.filename like '%办法%' or d.filename like '%指南%' or d.filename like '%通知%')
        order by s.document_id
        limit {count}
    """)
    docs = []
    for doc_id, filename, cloud in rows:
        chunks = psql(
            "select content from document_chunks where document_id = "
            f"{doc_id} order by id limit 3")
        sample = ""
        for (content,) in chunks:
            sample += CHAPTER_PREFIX.sub("", content or "")
            if len(sample) >= SAMPLE_CHARS:
                break
        sample = re.sub(r"\s+", " ", sample).strip()[:SAMPLE_CHARS]
        title = re.sub(r"_\d+$", "", re.sub(r"\.\w+$", "", filename)).replace("_", " ")
        docs.append({"id": doc_id, "title": title or filename,
                     "sample": sample, "cloud": cloud.strip()})
    return docs


def local_summary(prompt):
    body = json.dumps({
        "model": MODEL,
        "messages": [{"role": "user", "content": prompt}],
        "stream": False,
        # 与 ModelGateway 里的兜底模型参数保持一致
        "options": {"temperature": 0.7, "num_ctx": 4096},
    }).encode()
    request = urllib.request.Request(
        OLLAMA + "/api/chat", data=body,
        headers={"Content-Type": "application/json"})
    started = time.time()
    with urllib.request.urlopen(request, timeout=600) as response:
        data = json.loads(response.read())
    return data["message"]["content"].strip(), time.time() - started


def split_keywords(text):
    """剥出关键词段。注意本地模型常把摘要和「关键词：」挤在同一行，
    所以按匹配位置切，不能按行切（按行切会把整段摘要当关键词丢掉）"""
    match = KEYWORD_LINE.search(text)
    if not match:
        return text.strip(), ""
    return text[:match.start()].strip(), text[match.end():].strip()


def keyword_count(keywords):
    """提示词要求空格分隔，本地模型爱用顿号，两种都认"""
    return len([w for w in re.split(r"[\s、,，]+", keywords) if w])


def audit(summary, keywords):
    """把「提示词里的硬要求」逐条变成可判定的指标"""
    return {
        "字数": len(summary),
        "超200": len(summary) > 260,          # 留一点余量：中文按字数算本来就粗
        "空话开头": summary.startswith(("本文", "该文档", "这份资料", "本文件介绍")),
        "分点/换行": ("\n" in summary) or bool(re.search(r"(^|\s)[1-4][.、]", summary)),
        "带关键词行": bool(keywords),
        "关键词数": keyword_count(keywords),
    }


def main():
    count = int(sys.argv[1]) if len(sys.argv) > 1 else 8
    docs = load(count)
    print(f"样本 {len(docs)} 篇，模型 {MODEL}，温度 0.7，串行调用\n")

    rows = []
    for doc in docs:
        text, cost = local_summary(PROMPT.format(title=doc["title"], sample=doc["sample"]))
        summary, keywords = split_keywords(text)
        check = audit(summary, keywords)
        rows.append((doc, summary, keywords, cost, check))
        print(f"── [{doc['id']}] {doc['title'][:40]}  本地 {cost:.1f}s / {check['字数']} 字")

    print("\n" + "=" * 100)
    print("逐篇对照（云端 vs 本地）")
    for doc, summary, keywords, cost, check in rows:
        print(f"\n【{doc['id']}】{doc['title'][:50]}")
        print(f"  云端({len(doc['cloud'])}字)：{doc['cloud'][:260]}")
        print(f"  本地({check['字数']}字, {cost:.1f}s)：{summary[:260]}")
        print(f"  关键词：{keywords[:60] or '（缺失）'}")

    print("\n" + "=" * 100)
    total = sum(r[3] for r in rows)
    print(f"单篇耗时：{total / len(rows):.1f}s 均值，{min(r[3] for r in rows):.1f}s~"
          f"{max(r[3] for r in rows):.1f}s")
    for key in ("超200", "空话开头", "分点/换行", "带关键词行"):
        hit = sum(1 for r in rows if r[4][key])
        print(f"  {key}: {hit}/{len(rows)}")
    print(f"  平均字数：{sum(r[4]['字数'] for r in rows) / len(rows):.0f}")
    print(f"  平均关键词数：{sum(r[4]['关键词数'] for r in rows) / len(rows):.1f}")
    print(f"\n全量外推（20038 篇，串行）：{20038 * total / len(rows) / 3600:.1f} 小时；"
          f"并发 2 约 {20038 * total / len(rows) / 3600 / 2:.1f} 小时（受 CPU 核数限制，未必线性）")


if __name__ == "__main__":
    main()
