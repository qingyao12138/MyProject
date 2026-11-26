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
    void uploadDocument(MultipartFile file, Long uploaderId, String source);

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