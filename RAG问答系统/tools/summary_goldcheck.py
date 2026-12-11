"""把「本地 qwen2.5:7b 写的摘要」放进摘要通道，看它到底能不能召回对文件。

问题：LLM 摘要精化卡在云端配额，能不能用本地 7B 把剩下 2 万篇跑完？
光看格式（字数/关键词）不够，真正要回答的是：**换了本地摘要，检索会不会变差**。

做法（只读，不改库）：
  1. 取文档级金标 12 题（tools/_gold_doclevel.jsonl），每题有一个"该命中的文件"；
  2. 对每个金标文件生成一份本地 7B 摘要（提示词与线上完全一致）；
  3. 用 bge-m3 分别编码「问题」「该文件现在的摘要」「该文件的新摘要」；
  4. 在 document_summaries 全表（20371 行）里数「比它更近的有几条」，得到名次；
  5. 对照：现在的名次 vs 换成 7B 摘要后的名次，以及是否还在 docK=8 以内。

用法：
    python tools/summary_goldcheck.py
"""
import json
import re
import subprocess
import sys
import time
import urllib.request

OLLAMA = "http://localhost:11434"
CHAT_MODEL = "qwen2.5:7b"
EMBED_MODEL = "bge-m3"
DOC_K = 8          # 摘要通道每轮取前 8 篇文档（rag.summary.doc-k）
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

# 严格版提示词：要求写明「谁负责 / 适用对象 / 具体数字时限材料」，并禁止只报菜名的句子。
# 默认提示词下 7B 只写 35~98 字（要求 120~200），摘要薄到检索用不上。
PROMPT_STRICT = """你是高校知识库的文档摘要器。请为下面这份资料写一段供检索用的摘要。

文件名：{title}
正文节选：{sample}

写法要求（务必逐条满足）：
1. 全文 150~200 字，一段连续文字，不分点、不换行、不写小标题。
2. 第一句写「谁据什么管什么事」，必须出现文件里的具体适用对象和负责部门，
   例如「本文件由教务处负责，规定全日制本科生申请转专业的条件与办理流程」。
3. 后面 2~3 句必须写出**具体的条件、数字、时限、地点、材料**，能在节选里找到的都写上；
   禁止写「包括××等方面」「涉及××等内容」这类只报菜名不报内容的句子。
4. 禁止出现「本文」「该文档」「本文件介绍了」这种空话开头。
5. 最后另起一行写「关键词：」加 4~8 个节选里出现过的名词，用空格分隔。

只输出摘要与关键词行。
"""

CHAPTER_PREFIX = re.compile(r"^【[^】]{1,60}】")
KEYWORD_LINE = re.compile(r"关键词\s*[:：]")


def psql(sql):
    out = subprocess.run(
        ["docker", "exec", "-i", "rag-postgres", "psql", "-U", "postgres",
         "-d", "student_rag", "-tAF", "\t", "-c", sql],
        capture_output=True, text=True, encoding="utf-8")
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip()[:300])
    return [line.split("\t") for line in out.stdout.splitlines() if line.strip()]


def post(url, payload, timeout=600):
    request = urllib.request.Request(
        url, data=json.dumps(payload).encode(),
        headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read())


def embed(text):
    return post(OLLAMA + "/api/embeddings", {"model": EMBED_MODEL, "prompt": text})["embedding"]


def literal(vector):
    return "[" + ",".join(f"{value:.6f}" for value in vector) + "]"


def local_summary(title, sample, template=None):
    data = post(OLLAMA + "/api/chat", {
        "model": CHAT_MODEL,
        "messages": [{"role": "user", "content": (template or PROMPT).format(title=title, sample=sample)}],
        "stream": False,
        "options": {"temperature": 0.7, "num_ctx": 4096},
    })
    text = data["message"]["content"].strip()
    match = KEYWORD_LINE.search(text)
    return (text[:match.start()].strip() if match else text), time.time()


def doc_head(doc_id):
    chunks = psql(f"select content from document_chunks where document_id = {doc_id} order by id limit 3")
    text = ""
    for (content,) in chunks:
        text += CHAPTER_PREFIX.sub("", content or "")
        if len(text) >= SAMPLE_CHARS:
            break
    return re.sub(r"\s+", " ", text).strip()[:SAMPLE_CHARS]


def clean_title(filename):
    """与 DocumentTitle 对齐：去扩展名、去 _数字 后缀、下划线转空格"""
    title = re.sub(r"\.\w+$", "", filename)
    title = re.sub(r"_\d+$", "", title)
    return title.replace("_", " ").strip()


def rank_of(question_vector, summary_vector=None, doc_id=None):
    """返回"比目标更近的摘要条数"。
    summary_vector 为空时用库里该文档现有的向量；否则用传进来的新向量。"""
    q = literal(question_vector)
    if summary_vector is None:
        rows = psql(f"""
            select (select count(*) from document_summaries
                    where (embedding <=> '{q}') < (select embedding <=> '{q}'
                          from document_summaries where document_id = {doc_id}))
        """)
    else:
        v = literal(summary_vector)
        rows = psql(f"""
            select count(*) from document_summaries
            where (embedding <=> '{q}') < ('{v}'::vector <=> '{q}'::vector)
        """)
    return int(rows[0][0])


def main():
    strict = "--strict" in sys.argv
    template = PROMPT_STRICT if strict else PROMPT
    gold = [json.loads(line) for line in open("tools/_gold_doclevel.jsonl", encoding="utf-8")]

    print(f"文档级金标 {len(gold)} 题，摘要通道 docK={DOC_K}，"
          f"提示词：{'严格版' if strict else '线上默认版'}\n")
    header = f"{'题':4} {'问题':28} {'现摘要名次':>6} {'7B摘要名次':>6} {'现':>3} {'7B':>3} {'字数':>5}"
    print(header)
    print("-" * len(header.encode("gbk", errors="ignore")))

    before_hit = after_hit = 0
    rows = []
    for item in gold:
        found = psql(f"select id from documents where filename = '{item['doc_name']}' limit 1")
        if not found:
            print(f"{item['qid']:4} 找不到文件：{item['doc_name']}")
            continue
        doc_id = int(found[0][0])
        title = clean_title(item["doc_name"])
        summary, _ = local_summary(title, doc_head(doc_id), template)

        question_vector = embed(item["question"])
        local_vector = embed(title + "\n" + summary)

        before = rank_of(question_vector, doc_id=doc_id)
        after = rank_of(question_vector, summary_vector=local_vector)
        before_hit += before < DOC_K
        after_hit += after < DOC_K

        rows.append((item["qid"], summary))
        print(f"{item['qid']:4} {item['question'][:26]:28} {before:>6} {after:>6} "
              f"{'✓' if before < DOC_K else '·':>3} {'✓' if after < DOC_K else '·':>3} "
              f"{len(summary):>5}")

    print(f"\n摘要通道命中（名次 < {DOC_K}）：现摘要 {before_hit}/{len(rows)}，"
          f"7B 摘要 {after_hit}/{len(rows)}")


if __name__ == "__main__":
    main()
