package org.example.demo.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.demo.entity.Document;
import org.example.demo.vo.DocumentVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface KnowledgeService {

    /**
     * 上传文档
     *
     * @param source 资料出处，如「用户上传」「官网抓取」；为空时按用户上传处理
     */
    /**
     * 上传并入库，返回新文档 id。
     * <p>
     * {@code autoApprove} 为 true 时直接置为「已发布」——批量导入清洗过的语料用它。
     * 注意：置为已发布不等于可检索，分块向量要等「重建索引」才生成。
     */
    Long uploadDocument(MultipartFile file, Long uploaderId, String source, boolean autoApprove);

    default Long uploadDocument(MultipartFile file, Long uploaderId, String source) {
        return uploadDocument(file, uploaderId, source, false);
    }

    /**
     * 把一段纯文本直接入库并向量化（部门答疑的回答沉淀用）。
     * <p>
     * 与普通上传的区别：跳过「待审核」状态直接发布（管理员回答即终稿），
     * 不走文件解析（文本已经是成品），切分/向量化/摘要与普通文档同一套管线，
     * 保证问答沉淀的知识在检索侧和普通文档无差别。
     *
     * @param filename     展示用文件名（如「部门答疑_教务处_2026-11-24」）
     * @param text         问答正文（问 + 答）
     * @param uploaderId   录入人（回答的管理员）
     * @param departmentId 归属部门（回答者部门；超管代答时为 NULL）
     * @return 新文档 id（用于 pending_questions.document_id 溯源）
     */
    Long ingestTextDocument(String filename, String text, Long uploaderId, Long departmentId);

    /**
     * 分页获取文档列表。
     * <p>
     * 库里 2 万篇文档，原实现一次 selectList 全量返回（约 4~6MB JSON），
     * 前端 el-table 再渲染 2 万行 DOM——打开管理页就白屏十几秒。
     *
     * @param status  按审核状态过滤，null 表示全部
     * @param keyword 按文件名模糊搜索，空表示不过滤
     */
    /**
     * 文档分页。
     *
     * @param scope all=全部 / mine=本部门 / global=全校共享（未归属部门）
     * @param operatorId 当前账号 id，用于计算每行的 editable
     * @param role 当前账号角色
     */
    Page<DocumentVO> getDocumentList(int page, int size, String keyword, Integer status,
                                     String scope, Long operatorId, String role);

    /**
     * 审核文档
     */
    void reviewDocument(Long documentId, Integer status, Long operatorId, String role);

    /**
     * 删除文档
     */
    void deleteDocument(Long documentId, Long operatorId, String role);

    /**
     * 批量删除文档（管理端多选后一次清理）。
     * <p>
     * 与单条删除的区别只在「一次处理多个」：逐条独立校验权限与清理，
     * 某一条越权或不存在不影响其余，最后返回成功/失败统计，前端据此提示。
     *
     * @return {@code deleted} 成功条数、{@code failed} 失败明细（id + 原因）、
     *         {@code total} 请求条数
     */
    Map<String, Object> deleteDocuments(List<Long> documentIds, Long operatorId, String role);

    /**
     * 读取文档正文（管理端「点开阅读」用）。
     * <p>
     * 正文按分块顺序拼回来：分块就是入库时切好的原文，不再单独存一份全文，
     * 避免同一份内容两处不一致。超长文档只返回前若干字符，由 {@code truncated} 标记告知。
     *
     * @return filename / source / status / createTime / content / chunkCount / truncated
     */
    Map<String, Object> previewDocument(Long documentId, Long operatorId, String role);

    /**
     * 按文件名取正文，供问答页的「依据原文」补读。
     * <p>
     * 历史记录里只存了逗号分隔的文档名（没有 id，也没有正文），点开依据时用它反查。
     * 不做部门范围校验：这条资料本来就是该回答引用的出处，能看见回答就能读原文。
     * 同名多篇取最新一篇已发布的。
     */
    Map<String, Object> previewDocumentByName(String filename);

    /**
     * 全量重建分块向量。
     * <p>
     * 只对已审核通过（status=1）的文档向量化，返回重建的文档数、分块数与耗时，
     * 供数据迁移或更换向量模型后补齐索引使用。
     */
    Map<String, Object> rebuildAllVectors();

    /**
     * 回填关键词通道的倒排索引（content_tsv）。
     * <p>
     * 只处理 content_tsv 为空的分块，可以重复执行、断点续跑。
     * 切换 {@code rag.hybrid.keyword-mode=tsvector} 之前必须跑完，
     * 否则关键词通道会召回为空，混合检索退化成纯向量。
     *
     * @param batchSize 每批处理的分块数
     */
    Map<String, Object> reindexTerms(int batchSize);
}