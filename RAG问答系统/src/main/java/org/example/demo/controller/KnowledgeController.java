package org.example.demo.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.DeleteDocumentsRequest;
import org.example.demo.dto.ImportTask;
import org.example.demo.entity.Document;
import org.example.demo.service.DocumentSummaryService;
import org.example.demo.service.KnowledgeImportService;
import org.example.demo.service.KnowledgeService;
import org.example.demo.util.AuthUtils;
import org.example.demo.util.QueryCache;
import org.example.demo.util.SemanticAnswerCache;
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
    private final SemanticAnswerCache semanticCache;
    private final DocumentSummaryService documentSummaryService;
    private final KnowledgeImportService knowledgeImportService;

    @AuditLog(module = "KNOWLEDGE", action = "上传文档")
    @PostMapping("/upload")
    public Result<Void> uploadDocument(@RequestParam("file") MultipartFile file,
                                       @RequestParam(value = "source", required = false) String source,
                                       @RequestParam(value = "autoApprove", required = false,
                                               defaultValue = "false") boolean autoApprove,
                                       Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        // 跳过审核只给超级管理员与学校管理员：其他角色即使带上 autoApprove
        // 也按「待审核」落库，避免自己传、自己绕过审核流程
        boolean allowAuto = autoApprove && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())
                        || "ROLE_SCHOOL_ADMIN".equals(a.getAuthority()));
        knowledgeService.uploadDocument(file, userId, source, allowAuto);
        return Result.success();
    }

    /**
     * 从服务器目录批量导入（异步）。只允许导入白名单根目录下的文件。
     * 返回 taskId，前端轮询 /import/tasks/{id} 看进度。
     */
    @AuditLog(module = "KNOWLEDGE", action = "批量导入")
    @PostMapping("/import/path")
    public Result<Map<String, Object>> importPath(@RequestBody Map<String, Object> body,
                                                  Authentication authentication) {
        String path = body.get("path") == null ? null : String.valueOf(body.get("path"));
        boolean autoApprove = Boolean.TRUE.equals(body.get("autoApprove"));
        ImportTask task = knowledgeImportService.start(
                path, autoApprove, AuthUtils.userId(authentication));
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("taskId", task.getId());
        data.put("total", task.getTotal());
        data.put("path", task.getPath());
        return Result.success(data);
    }

    /**
     * 目录选择器用：列出白名单根目录（或指定子目录）下的一级子目录。
     * <p>
     * 用 POST + JSON 而不是 GET 查询参数：路径里全是 "/"，经过 URL 编码会变成 %2F，
     * Tomcat 默认不放行编码斜杠（实测 400「只能导入以下目录内的文件」）。
     * </p>
     */
    @PostMapping("/import/dirs")
    public Result<List<Map<String, Object>>> importDirs(@RequestBody Map<String, Object> body) {
        String path = body.get("path") == null ? null : String.valueOf(body.get("path"));
        return Result.success(knowledgeImportService.listDirs(path));
    }

    @GetMapping("/import/tasks/{id}")
    public Result<ImportTask> importTask(@PathVariable String id) {
        return Result.success(knowledgeImportService.get(id));
    }

    @PostMapping("/import/tasks/{id}/cancel")
    public Result<Void> cancelImport(@PathVariable String id) {
        knowledgeImportService.cancel(id);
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

    /** 管理端点开文档阅读：返回按分块拼回的正文，供列表页弹窗展示 */
    @GetMapping("/documents/{id}/content")
    public Result<Map<String, Object>> previewDocument(@PathVariable Long id,
                                                      Authentication authentication) {
        return Result.success(knowledgeService.previewDocument(
                id, AuthUtils.userId(authentication), AuthUtils.roleOf(authentication)));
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
     * 批量删除文档：管理端多选后一次清理。
     * <p>
     * 用 POST 传 JSON 而不是 DELETE 带 body：DELETE 带请求体在各代理/网关里支持不一致，
     * 而且这里传的是一组 id，语义上更像「提交一个批量操作」。
     * 权限与单条删除一致（knowledge:delete），每条仍做部门级校验。
     */
    @AuditLog(module = "KNOWLEDGE", action = "批量删除文档")
    @PostMapping("/delete-batch")
    public Result<Map<String, Object>> deleteDocuments(@RequestBody DeleteDocumentsRequest request,
                                                       Authentication authentication) {
        List<Long> ids = request == null ? null : request.getIds();
        return Result.success(knowledgeService.deleteDocuments(ids,
                AuthUtils.userId(authentication), AuthUtils.roleOf(authentication)));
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
        int cleared = queryCache.clear();
        semanticCache.clear();
        return Result.success(Map.of("cleared", cleared, "semanticCleared", true));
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