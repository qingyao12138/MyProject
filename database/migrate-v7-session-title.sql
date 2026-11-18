-- v7: 会话自定义标题
-- 会话目前是「按 session_id 隐式聚合」的，没有会话表。重命名只需要一个标题字段：
-- 同一 session 的多轮记录都写同一个标题，前端优先显示它，为空时回落首/末轮问题。
-- 不做独立会话表的原因：一次改名要写这一张表 + 迁移历史数据 + 建索引，
-- 而这里的需求只有"改个名字"，一列就够，代价是多存几份重复标题（每个会话几轮，可忽略）。
ALTER TABLE chat_history ADD COLUMN IF NOT EXISTS session_title varchar(200);

-- 历史搜索按用户 + 时间过滤后做 ILIKE，这个索引让"我的历史"分页扫描稳定
CREATE INDEX IF NOT EXISTS idx_chat_history_user_time ON chat_history (user_id, create_time DESC);
