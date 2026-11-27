-- v20：清理历史遗留表 + 给全部业务表补注释
--
-- 背景：
--   * vector_store          —— 早期 Spring AI PgVectorStore 实验留下的表；
--                              现在向量存在 document_chunks.embedding，pom 里也没有
--                              pgvector starter，全仓库无引用。
--   * extractor_sync_state  —— 早期「外部数据库抽取器」的增量水位表；
--                              现在的数据库接入走 db_integration_settings + JSON 快照，
--                              全仓库无引用。
--   两张表都是空表，且没有任何视图/外键依赖，删除不影响运行。
--
-- 这个脚本幂等：表不存在时 DROP IF EXISTS 直接跳过；COMMENT 重复执行是覆盖。
-- 注释内容与 database/99z-comments.sql 保持一致，改的时候两处同步。

DROP TABLE IF EXISTS vector_store;
DROP TABLE IF EXISTS extractor_sync_state;

COMMENT ON TABLE users IS '账号主表：密码哈希、状态、登录失败锁定、部门归属、令牌版本';
COMMENT ON TABLE roles IS '角色目录：name 为稳定标识，label 为中文名，builtin 标记内置角色不可删';
COMMENT ON TABLE user_roles IS '账号与角色的关联（本系统一人一角色，表结构支持多角色）';
COMMENT ON TABLE permissions IS '权限点目录：code 如 knowledge:review，module 用于页面分组';
COMMENT ON TABLE role_permissions IS '角色默认拥有的权限点';
COMMENT ON TABLE user_permissions IS '账号级权限例外：granted=1 额外授予，granted=0 从角色收回';
COMMENT ON TABLE departments IS '部门清单：名称、联系方式、软删标记';
COMMENT ON TABLE pending_questions IS '拒答问题流转单：建议部门、认领部门、回答与入库文档';
COMMENT ON TABLE documents IS '文档元数据：状态、来源、发布时间、部门归属、内容哈希去重';
COMMENT ON TABLE document_chunks IS '检索核心：切片正文、1024 维向量、全文索引、父块指针';
COMMENT ON TABLE document_parents IS '父块：相邻切片合并后的上下文窗口，命中子块后回溯使用';
COMMENT ON TABLE document_summaries IS '文档级摘要索引：粗粒度召回，先用摘要找文档，再在文档内取块';
COMMENT ON TABLE document_tables IS '结构化表格：从 Excel/PDF 抽出的行列数据，NL2SQL 数据源';
COMMENT ON TABLE chat_history IS '问答历史：问题、回答、引用来源、会话标识';
COMMENT ON TABLE user_memory IS '用户长期记忆，跨会话生效';
COMMENT ON TABLE answer_feedback IS '单条答案的赞/踩与原因，用于满意度与知识缺口分析';
COMMENT ON TABLE feedback IS '用户对系统整体的意见反馈与处理状态';
COMMENT ON TABLE navigation IS '办事导航：流程名、材料、步骤、负责部门与联系方式';
COMMENT ON TABLE operation_log IS '审计日志：谁、从哪、做了什么、结果与耗时';
COMMENT ON TABLE db_integration_settings IS '外部数据库接入总开关（单行，id=1）';

-- 视图由 scripts/setup-reader.sh 创建，这里用 DO 块判断，避免手动执行时报错
DO $$
BEGIN
    IF to_regclass('public.document_tables_public') IS NOT NULL THEN
        EXECUTE 'COMMENT ON VIEW document_tables_public IS '
             || quote_literal('视图：只暴露已发布未删除文档的结构化表格，供只读账号查询');
    END IF;
END $$;
