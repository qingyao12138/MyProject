package org.example.demo.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.IntegrationProperties;
import org.example.demo.util.ChineseTokenizer;
import org.example.demo.util.PgVectors;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 把导出器产出的「一张表一个 JSON」写进知识库。
 *
 * <p>为什么单独一个类：解析、拼文本、切块、向量化、落库是一条事务链，
 * 跟「调导出器」那层 HTTP 编排分开，出错时能一眼看出是哪一段的问题。</p>
 *
 * <p>幂等策略：documents.source 记成 {@code 数据库接入:<表名>}，
 * 每次导入先按这个 source 物理删掉上一次的文档和分块，再整表重建——
 * 不比对行级差异，因为整库导出本来就是全量快照。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbJsonImporter {

    private final DbChunkWriter chunkWriter;
    private final ObjectMapper objectMapper;
    private final EmbeddingModel embeddingModel;
    private final ChineseTokenizer tokenizer;
    private final IntegrationProperties props;

    /** 一次导入的结果 */
    public record ImportedTable(String table, long rows, int chunks) {
    }

    /**
     * 导入一个表 JSON。
     *
     * @param json       导出器给的 JSON 字节
     * @param uploaderId 触发这次接入的管理员（写进 documents.uploader_id 便于溯源）
     */
    public ImportedTable importTable(byte[] json, long uploaderId) throws IOException {
        JsonNode root = objectMapper.readTree(json);
        String table = root.path("table").asText("unknown");

        List<String> columns = new ArrayList<>();
        Set<String> primaryKeys = new HashSet<>();
        for (JsonNode column : root.path("columns")) {
            String name = column.path("name").asText("");
            if (name.isBlank()) {
                continue;
            }
            columns.add(name);
            if (column.path("primaryKey").asBoolean(false)) {
                primaryKeys.add(name);
            }
        }

        List<String> chunks = new ArrayList<>();
        long rows = 0;
        for (JsonNode row : root.path("rows")) {
            String body = rowText(row, columns);
            if (body.isBlank()) {
                continue;
            }
            rows++;
            String header = "【表 " + table + "｜记录 " + rowKey(row, primaryKeys) + "】";
            for (String part : split(body)) {
                chunks.add(header + "\n" + part);
            }
        }

        if (chunks.isEmpty()) {
            log.info("表 {} 没有可导入的内容，跳过", table);
            return new ImportedTable(table, rows, 0);
        }

        List<float[]> vectors = embed(chunks);
        Long documentId = replaceDocument(table, uploaderId, chunks, vectors);
        log.info("表 {} 导入完成：{} 行，{} 块，文档ID {}", table, rows, chunks.size(), documentId);
        return new ImportedTable(table, rows, chunks.size());
    }

    /** 覆盖写：先删该表上一次的文档与分块，再整表重建（同一事务，交给独立的 Bean 才有事务） */
    private Long replaceDocument(String table, long uploaderId,
                                 List<String> chunks, List<float[]> vectors) {
        return chunkWriter.replace(props.getSourcePrefix() + ":" + table, table, uploaderId, chunks, vectors);
    }

    /* ---------------- 文本化 ---------------- */

    private String rowText(JsonNode row, List<String> columns) {
        StringBuilder builder = new StringBuilder();
        for (String column : columns) {
            JsonNode value = row.get(column);
            if (value == null || value.isNull()) {
                continue;
            }
            String text = value.isValueNode() ? value.asText() : value.toString();
            if (text == null || text.isBlank()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append('；');
            }
            builder.append(column).append('=').append(text.strip());
        }
        return builder.toString();
    }

    private String rowKey(JsonNode row, Set<String> primaryKeys) {
        if (primaryKeys.isEmpty()) {
            return "-";
        }
        StringBuilder builder = new StringBuilder();
        for (String key : primaryKeys) {
            JsonNode value = row.get(key);
            if (value == null || value.isNull()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(',');
            }
            builder.append(value.asText());
        }
        return builder.isEmpty() ? "-" : builder.toString();
    }

    /** 按分号切段，攒到目标字数就断，避免一行文本被截成半个词 */
    private List<String> split(String body) {
        int limit = Math.max(120, props.getChunkChars());
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String segment : body.split("；")) {
            if (!current.isEmpty() && current.length() + segment.length() + 1 > limit) {
                parts.add(current.toString());
                current.setLength(0);
            }
            if (!current.isEmpty()) {
                current.append('；');
            }
            current.append(segment);
        }
        if (!current.isEmpty()) {
            parts.add(current.toString());
        }
        return parts;
    }

    private List<float[]> embed(List<String> chunks) {
        List<float[]> vectors = new ArrayList<>(chunks.size());
        int batch = Math.max(1, props.getEmbedBatch());
        for (int from = 0; from < chunks.size(); from += batch) {
            vectors.addAll(embeddingModel.embed(chunks.subList(from, Math.min(from + batch, chunks.size()))));
        }
        return vectors;
    }
}
