-- ============================================================
-- 多粒度索引：文档摘要索引（Document Summary Index）
-- ============================================================
-- 为什么需要这一层：
--   分块检索回答的是「哪一段话里有答案」，而学生有一类问题问的是「哪份资料讲这件事」
--   （「学校对转专业有什么规定」「有没有关于实验室安全的文件」）。这类问题的答案边界
--   由整篇文档划定，切成 400 字的块之后，"这是一份关于什么的规定"的信息被切散了——
--   向量通道只能找到正文里恰好出现该问法的那一块，覆盖率通道又会被泛词带偏。
--
--   所以在块之上再建一层「一篇文档一行」的摘要索引：先用摘要做文档级粗筛，
--   再回到该文档内部取与问题最相关的块。两级粒度，粗的负责"找对文件"，细的负责"找对段落"。
--
-- 两个来源（不要混用）：
--   extractive —— 文件名 + 章节标题 + 各章首段拼成的结构化摘要，不调模型，全库秒级铺满。
--                 它保证文档级召回对全库都有覆盖，不会出现"新上传的资料在摘要层查不到"。
--   llm        —— 让对话模型读节选后写的自然语言摘要。语义密度更高，但对 2 万篇文档
--                 全量调用既慢又花钱，所以按批精化，逐步替换 extractive 版本。
--
-- 检索侧只认 summary + embedding，不区分来源，两条路可以混着用。
-- ============================================================

CREATE TABLE IF NOT EXISTS document_summaries (
    document_id BIGINT PRIMARY KEY,
    summary     TEXT NOT NULL,                          -- 摘要正文（100~300 字）
    keywords    TEXT,                                   -- 空格分隔的关键词，只用于展示与调试
    embedding   VECTOR(1024),                           -- bge-m3 向量，检索用
    origin      TEXT NOT NULL DEFAULT 'extractive',      -- extractive / llm
    char_count  INT,                                    -- 摘要字数，便于发现异常空摘要
    created_at  TIMESTAMP DEFAULT NOW(),
    updated_at  TIMESTAMP DEFAULT NOW()
);

-- 摘要向量召回走 HNSW：2 万行虽然顺序扫也只要几十毫秒，
-- 但这一步在每次问答的召回链路上，能省就省，且索引维护成本极低
CREATE INDEX IF NOT EXISTS idx_document_summaries_embedding
    ON document_summaries USING hnsw (embedding vector_cosine_ops);

CREATE INDEX IF NOT EXISTS idx_document_summaries_origin
    ON document_summaries(origin);

COMMENT ON TABLE  document_summaries IS '文档级摘要索引：粗粒度召回，先用摘要找文档，再在文档内取块';
COMMENT ON COLUMN document_summaries.origin IS '摘要来源：extractive=结构化拼装（零成本），llm=模型生成（语义更好）';
