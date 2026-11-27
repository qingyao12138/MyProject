-- 表注释：必须在所有建表脚本（含 nt_01 / nt_02 / migrate-v*）之后执行。
-- docker-compose 与 scripts/verify-empty-db.sh 都以 99z 前缀挂载本文件。
--
-- 用 to_regclass 判断存在性：这份文件也会被单独拿去修老库，
-- 老库可能缺某张表，直接 COMMENT 会中断整个脚本。
--
-- 内容与 migrate-v20-cleanup-legacy.sql 保持一致，改注释时两处同步。

DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT * FROM (VALUES
            ('users',                   '账号主表：密码哈希、状态、登录失败锁定、部门归属、令牌版本'),
            ('roles',                   '角色目录：name 为稳定标识，label 为中文名，builtin 标记内置角色不可删'),
            ('user_roles',              '账号与角色的关联（本系统一人一角色，表结构支持多角色）'),
            ('permissions',             '权限点目录：code 如 knowledge:review，module 用于页面分组'),
            ('role_permissions',        '角色默认拥有的权限点'),
            ('user_permissions',        '账号级权限例外：granted=1 额外授予，granted=0 从角色收回'),
            ('departments',             '部门清单：名称、联系方式、机构分类（党群/行政/教学/教辅/附属/校办企业）、软删标记'),
            ('pending_questions',       '拒答问题流转单：建议部门、认领部门、回答与入库文档'),
            ('documents',               '文档元数据：状态、来源、发布时间、部门归属、内容哈希去重'),
            ('document_chunks',         '检索核心：切片正文、1024 维向量、全文索引、父块指针'),
            ('document_parents',        '父块：相邻切片合并后的上下文窗口，命中子块后回溯使用'),
            ('document_summaries',      '文档级摘要索引：粗粒度召回，先用摘要找文档，再在文档内取块'),
            ('document_tables',         '结构化表格：从 Excel/PDF 抽出的行列数据，NL2SQL 数据源'),
            ('chat_history',            '问答历史：问题、回答、引用来源、会话标识'),
            ('user_memory',             '用户长期记忆，跨会话生效'),
            ('answer_feedback',         '单条答案的赞/踩与原因，用于满意度与知识缺口分析'),
            ('feedback',                '用户对系统整体的意见反馈与处理状态'),
            ('navigation',              '办事导航：流程名、材料、步骤、负责部门与联系方式'),
            ('operation_log',           '审计日志：谁、从哪、做了什么、结果与耗时'),
            ('db_integration_settings', '外部数据库接入总开关（单行，id=1）')
        ) AS v(tbl, cmt)
    LOOP
        IF to_regclass('public.' || r.tbl) IS NOT NULL THEN
            EXECUTE format('COMMENT ON TABLE %I IS %L', r.tbl, r.cmt);
        END IF;
    END LOOP;

    IF to_regclass('public.document_tables_public') IS NOT NULL THEN
        EXECUTE 'COMMENT ON VIEW document_tables_public IS '
             || quote_literal('视图：只暴露已发布未删除文档的结构化表格，供只读账号查询');
    END IF;
END $$;
