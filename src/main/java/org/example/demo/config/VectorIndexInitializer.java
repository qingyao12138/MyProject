package org.example.demo.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.service.KnowledgeService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * 启动时检查向量索引是否完整。
 * <p>
 * 换了向量模型、从旧版本升级、或者批量补录文档之后，已审核文档可能有分块没向量，
 * 这类分块只能被关键词通道召回，会拉低语义检索的效果。这里做一次兜底检查，
 * 发现缺口就异步补建，不阻塞启动；Ollama 不可用时只告警，不影响服务可用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorIndexInitializer implements ApplicationRunner {

    private static final String PENDING_SQL = """
            SELECT count(*)
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            WHERE dc.embedding IS NULL
            """;

    private final JdbcTemplate jdbcTemplate;
    private final KnowledgeService knowledgeService;

    @Override
    public void run(ApplicationArguments args) {
        CompletableFuture.runAsync(() -> {
            try {
                Long pending = jdbcTemplate.queryForObject(PENDING_SQL, Long.class);
                if (pending == null || pending == 0) {
                    return;
                }
                log.info("检测到{}个分块缺少向量，开始后台补建", pending);
                knowledgeService.rebuildAllVectors();
            } catch (Exception e) {
                log.warn("向量索引检查失败，可稍后手动调用 POST /api/knowledge/reindex 重建：{}", e.getMessage());
            }
        });
    }
}
