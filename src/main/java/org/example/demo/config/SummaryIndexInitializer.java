package org.example.demo.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.service.DocumentSummaryService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 启动时确保摘要索引的表结构存在，并报告覆盖率。
 * <p>
 * 为什么在这里建表而不是只靠 database/*.sql：`database/init.sql` 只在数据卷首次初始化时
 * 由 PostgreSQL 执行一次。已经跑起来的库升级到本版本时，init.sql 不会重跑，
 * 于是摘要通道会在每次检索时抛"relation does not exist"——而这个异常发生在
 * CompletableFuture 里，会顺着 join() 把整个检索打断，表现为"所有问题都答不出来"。
 * <p>
 * 建表语句与 {@code database/nt_02_document_summaries.sql} 保持一致，两边都改。
 * 只建表不建数据：2 万篇文档的摘要构建要跑几分钟到几小时，绝不能挂在启动路径上，
 * 缺数据时只打日志提示调用哪个接口。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SummaryIndexInitializer implements ApplicationRunner {

    /**
     * 建表 + HNSW 索引，全部幂等
     */
    private static final String DDL = """
            CREATE TABLE IF NOT EXISTS document_summaries (
                document_id BIGINT PRIMARY KEY,
                summary     TEXT NOT NULL,
                keywords    TEXT,
                embedding   VECTOR(1024),
                origin      TEXT NOT NULL DEFAULT 'extractive',
                char_count  INT,
                created_at  TIMESTAMP DEFAULT NOW(),
                updated_at  TIMESTAMP DEFAULT NOW()
            )
            """;

    private static final String INDEX_SQL = """
            CREATE INDEX IF NOT EXISTS idx_document_summaries_embedding
                ON document_summaries USING hnsw (embedding vector_cosine_ops)
            """;

    private final JdbcTemplate jdbcTemplate;

    private final DocumentSummaryService documentSummaryService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute(DDL);
            try {
                jdbcTemplate.execute(INDEX_SQL);
            } catch (Exception e) {
                // 没有 pgvector 或版本太老时索引建不出来，但不影响正确性，只影响召回速度
                log.warn("摘要索引的 HNSW 索引创建失败（检索会退化为顺序扫描）：{}", e.getMessage());
            }
            Map<String, Object> stats = documentSummaryService.stats();
            long missing = ((Number) stats.getOrDefault("missing", 0)).longValue();
            if (missing > 0) {
                log.info("摘要索引导航：已有 {} 篇 / 共 {} 篇，待构建 {} 篇。"
                                + "执行 POST /api/knowledge/summaries/build 补建",
                        stats.get("summarized"), stats.get("documents"), missing);
            } else {
                log.info("摘要索引覆盖完整：{} 篇（抽取式 {} / 模型 {}）",
                        stats.get("summarized"), stats.get("extractive"), stats.get("llm"));
            }
        } catch (Exception e) {
            log.warn("摘要索引初始化失败，文档级召回将不可用（块级检索不受影响）：{}", e.getMessage());
        }
    }
}
