-- v6: 文档表增加官网原文链接
-- 用途：前端依据标签展示「查看原文」，链接指向官网 CMS 原页面（/info/{栏目ID}/{文章ID}.htm）
-- 回填：tools/backfill_source_url.py 从 campus_data 各采集目录的 docs.jsonl 取「文件名 → URL」映射
ALTER TABLE documents ADD COLUMN IF NOT EXISTS source_url varchar(500);
CREATE INDEX IF NOT EXISTS idx_documents_source_url ON documents (source_url) WHERE source_url IS NOT NULL;
