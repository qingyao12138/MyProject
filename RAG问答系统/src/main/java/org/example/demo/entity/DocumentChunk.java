package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("document_chunks")
public class DocumentChunk {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long documentId;

    private String content;

    private Integer pageNum;

    /**
     * 分块向量，1024 维（约 4KB/行）。
     * <p>
     * {@code select = false}：查询时不返回这一列。向量召回走 Mapper 里的 SQL、
     * 写入走显式 set 后的 updateById，都不经过实体的默认 SELECT；
     * 而 attachFullText 这类「读整篇文档拼原文」的场景一旦把 4KB 向量一起读回来，
     * 一个 500 块的长文档就是 2MB 的无谓传输。
     */
    @TableField(select = false)
    private String embedding;

    /**
     * 所属父块（document_parents.id）。
     * <p>
     * 子块负责召回，父块负责提供上下文。为空表示该块还没建立父子关系，
     * 此时窗口扩展退回「按 id 取前后相邻块」的旧逻辑，不会因为迁移没跑完就丢上下文。
     */
    private Long parentId;
}
