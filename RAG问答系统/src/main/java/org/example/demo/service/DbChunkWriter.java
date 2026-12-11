package org.example.demo.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.util.ChineseTokenizer;
import org.example.demo.util.PgVectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次导入的落库动作，单独成 Bean 才吃得到 {@code @Transactional}。
 *
 * <p>（放在 {@link DbJsonImporter} 里自调用会被 Spring 代理绕过，事务不生效——
 * 表现是删完旧数据后写新数据失败，那一张表就空了。）</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbChunkWriter {

    private final JdbcTemplate jdbcTemplate;
    private final ChineseTokenizer tokenizer;

    /**
     * 用新的分块整体替换一份文档。
     *
     * @param source documents.source 的值，幂等替换的依据
     * @param table  表名，用于文件名
     */
    @Transactional
    public Long replace(String source, String table, long uploaderId,
                        List<String> chunks, List<float[]> vectors) {
        if (chunks.size() != vectors.size()) {
            throw new IllegalStateException("分块数与向量数不一致：" + chunks.size() + " / " + vectors.size());
        }

        jdbcTemplate.update(
                "DELETE FROM document_chunks WHERE document_id IN (SELECT id FROM documents WHERE source = ?)",
                source);
        jdbcTemplate.update("DELETE FROM documents WHERE source = ?", source);

        Long documentId = jdbcTemplate.queryForObject(
                "INSERT INTO documents (filename, source, status, uploader_id, deleted) "
                        + "VALUES (?, ?, 1, ?, 0) RETURNING id",
                Long.class, table + ".json", source, uploaderId);
        if (documentId == null) {
            throw new IllegalStateException("创建文档记录失败：" + table);
        }

        List<Object[]> args = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            String content = chunks.get(i);
            args.add(new Object[]{
                    documentId,
                    content,
                    PgVectors.toLiteral(vectors.get(i)),
                    // 关键词通道：分词在 Java 侧做，simple 配置不认中文
                    tokenizer.indexText(content)
            });
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO document_chunks (document_id, content, page_num, embedding, content_tsv) "
                        + "VALUES (?, ?, 1, ?::vector, to_tsvector('simple', ?))",
                args);
        log.debug("写入文档 {}：{} 块", documentId, chunks.size());
        return documentId;
    }
}
