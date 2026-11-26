package org.example.demo.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.entity.Document;
import org.example.demo.service.DocumentSummaryService;
import org.example.demo.service.KnowledgeService;
import org.example.demo.util.AuthUtils;
import org.example.demo.util.QueryCache;
import org.example.demo.vo.DocumentVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeService knowledgeService;
    private final QueryCache queryCache;
    private final DocumentSummaryService documentSummaryService;

    @AuditLog(module = "KNOWLEDGE", action = "上传文档")
    @PostMapping("/upload")
    public Result<Void> uploadDocument(@RequestParam("file") MultipartFile file,
                                       @RequestParam(value = "source", required = false) String source,
                                       Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        knowledgeService.uploadDocument(file, userId, source);
        return Result.success();
    }

    @GetMapping("/documents")
    public Result<Page<DocumentVO>> getDocumentList(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String scope,
            Authentication authentication) {
        return Result.success(knowledgeService.getDocumentList(
                page, size, keyword, status, scope,
                AuthUtils.userId(authentication), AuthUtils.roleOf(authentication)));
    }

    @AuditLog(module = "KNOWLEDGE", action = "审核文档")
    @PutMapping("/review/{id}")
    public Result<Void> reviewDocument(@PathVariable Long id, @RequestParam Integer status,
                                       Authentication authentication) {
        // 不校验的话传 99 会把文档置成未知状态并清空向量，且不再出现在任何列表里
        if (status == null || (status != 0 && status != 1 && status != 2)) {
            return Result.error(400, "status 只允许 0（待审核）/1（发布）/2（下架）");
        }
        knowledgeService.reviewDocument(id, status,
                AuthUtils.userId(authentication), AuthUtils.roleOf(authentication));
        return Result.success();
    }

    @AuditLog(module = "KNOWLEDGE", action = "删除文档")
    @DeleteMapping("/delete/{id}")
    public Result<Void> deleteDocument(@PathVariable Long id, Authentication authentication) {
        knowledgeService.deleteDocument(id,
                AuthUtils.userId(authentication), AuthUtils.roleOf(authentication));
        return Result.success();
    }

    /**
     * 全量重建分块向量，仅管理员可调用。
     * 用于更换向量模型、修复历史数据或批量导入后补齐索引。
     */
    @AuditLog(module = "KNOWLEDGE", action = "重建向量索引")
    @PostMapping("/reindex")
    public Result<Map<String, Object>> reindex() {
        return Result.success(knowledgeService.rebuildAllVectors());
    }

    /**
     * 回填关键词通道的倒排索引（document_chunks.content_tsv），仅管理员可调用。
     * <p>
     * 只处理还没建索引的分块，可以重复调用、断点续跑。
     * 把 {@code rag.hybrid.keyword-mode} 切成 {@code tsvector} 之前必须先把这里跑完，
     * 否则关键词通道会整路召回为空。
     *
     * @param batchSize 每批处理多少条分块，默认 500
     */
    @PostMapping("/reindex-terms")
    public Result<Map<String, Object>> reindexTerms(
            @RequestParam(defaultValue = "500") int batchSize) {
        return Result.success(knowledgeService.reindexTerms(batchSize));
    }

    /**
     * 清空问答链路的查询缓存。
     * <p>
     * 知识库的增删改已经会主动清缓存，这个接口是给两种场景兜底的：
     * 直接改数据库绕过接口导入资料之后，以及评测脚本需要在同一份数据上重复取真实耗时。
     */
    @AuditLog(module = "KNOWLEDGE", action = "清空检索缓存")
    @PostMapping("/cache/clear")
    public Result<Map<String, Object>> clearCache() {
        return Result.success(Map.of("cleared", queryCache.clear()));
    }

    /**
     * 构建文档摘要索引（粗粒度召回层），仅管理员可调用。
     * <p>
     * 两种模式：
     * <ul>
     *   <li>{@code extractive}：文件名 + 章节 + 首段拼装，不调模型，全库分钟级铺满；</li>
     *   <li>{@code llm}：让模型读节选写自然语言摘要，覆盖抽取式版本，按批精化。</li>
     * </ul>
     * 两种模式都只处理"还没做过"的文档，可反复调用、断点续跑。
     *
     * @param mode        构建方式，默认 extractive
     * @param limit       本次最多处理多少篇，默认 500
     * @param concurrency 模型摘要的并发数，默认 4；云端接口给太大会先撞限流
     */
    @PostMapping("/summaries/build")
    public Result<Map<String, Object>> buildSummaries(
            @RequestParam(defaultValue = "extractive") String mode,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(defaultValue = "4") int concurrency) {
        return Result.success("llm".equalsIgnoreCase(mode)
                ? documentSummaryService.buildLlm(limit, concurrency)
                : documentSummaryService.buildExtractive(limit));
    }

    /**
     * 摘要索引覆盖率。跑批量构建前用它确认待处理量，跑完用它复核是否有静默失败
     */
    @GetMapping("/summaries/stats")
    public Result<Map<String, Object>> summaryStats() {
        return Result.success(documentSummaryService.stats());
    }
}