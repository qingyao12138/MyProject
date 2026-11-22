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
     * 分页获取文档列表。
     * <p>
     * 库里 2 万篇文档，原实现一次 selectList 全量返回（约 4~6MB JSON），
     * 前端 el-table 再渲染 2 万行 DOM——打开管理页就白屏十几秒。
     *
     * @param status  按审核状态过滤，null 表示全部
     * @param keyword 按文件名模糊搜索，空表示不过滤
     */
    Page<DocumentVO> getDocumentList(int page, int size, String keyword, Integer status);

    /**
     * 审核文档
     */
    void reviewDocument(Long documentId, Integer status);

    /**
     * 删除文档
     */
    void deleteDocument(Long documentId);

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