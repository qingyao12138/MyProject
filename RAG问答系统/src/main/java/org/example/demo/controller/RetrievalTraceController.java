package org.example.demo.controller;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.entity.Document;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.service.RetrievalService;
import org.example.demo.util.RetrievalTrace;
import org.example.demo.vo.RetrievedChunk;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 检索链路追踪接口，供评测定位「gold 文档死在哪一步」。
 * <p>
 * 只做诊断，不参与线上链路：直接调用 {@link RetrievalService}，
 * 不走意图识别、查询改写和历史拼装，这样看到的才是检索本身的损失。
 * <p>
 * 挂在 /api/knowledge 下，权限点用 knowledge:trace（默认只授给 ADMIN），
 * 避免新增一条对普通用户开放的调试入口。
 */
@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class RetrievalTraceController {

    /**
     * 最终结果里列几篇文档，够看清 top5 就够了
     */
    private static final int FINAL_PREVIEW = 5;

    private final RetrievalService retrievalService;
    private final DocumentMapper documentMapper;

    @PostMapping("/trace")
    public Result<Map<String, Object>> trace(@RequestBody TraceRequest request) {
        if (request.getQuestion() == null || request.getQuestion().isBlank()) {
            return Result.error(400, "question 不能为空");
        }

        List<RetrievalTrace.Stage> stages;
        List<String> notes;
        RetrievalService.RetrievalResult result;
        RetrievalTrace.begin(request.getDocId(), request.getChunkId());
        try {
            result = retrievalService.retrieve(request.getQuestion(), request.getMode());
            notes = RetrievalTrace.notes();
        } finally {
            stages = RetrievalTrace.end();
        }

        List<RetrievedChunk> chunks = result.chunks();
        Map<Long, String> names = documentNames(chunks);

        List<Map<String, Object>> finalDocs = new ArrayList<>();
        int limit = Math.min(FINAL_PREVIEW, chunks.size());
        for (int i = 0; i < limit; i++) {
            RetrievedChunk chunk = chunks.get(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", i + 1);
            row.put("documentId", chunk.getDocumentId());
            row.put("documentName", names.get(chunk.getDocumentId()));
            row.put("vectorScore", round(chunk.getVectorScore()));
            row.put("rerankScore", round(chunk.getRerankScore()));
            finalDocs.add(row);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", request.getQuestion());
        body.put("terms", result.terms());
        body.put("costMs", result.costMs());
        body.put("vectorHits", result.vectorHits());
        body.put("keywordHits", result.keywordHits());
        body.put("summaryHits", result.summaryHits());
        body.put("reranked", result.reranked());
        body.put("stages", stages);
        body.put("notes", notes);
        body.put("final", finalDocs);
        return Result.success(body);
    }

    private Map<Long, String> documentNames(List<RetrievedChunk> chunks) {
        List<Long> ids = chunks.stream()
                .map(RetrievedChunk::getDocumentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new LinkedHashMap<>();
        for (Document document : documentMapper.selectBatchIds(ids)) {
            names.put(document.getId(), document.getFilename());
        }
        return names;
    }

    private Double round(Double value) {
        return value == null ? null : Math.round(value * 1000) / 1000.0;
    }

    @Data
    public static class TraceRequest {
        private String question;
        /** 要追踪的文档 id，通常来自 gold set */
        private Long docId;
        /** 可选，追踪具体分块；留空只跟文档 */
        private Long chunkId;
        /** vector / hybrid / rerank，留空走配置 */
        private String mode;
    }
}
