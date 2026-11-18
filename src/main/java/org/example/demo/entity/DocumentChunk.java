package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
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

    private String embedding;

    /**
     * 所属父块（document_parents.id）。
     * <p>
     * 子块负责召回，父块负责提供上下文。为空表示该块还没建立父子关系，
     * 此时窗口扩展退回「按 id 取前后相邻块」的旧逻辑，不会因为迁移没跑完就丢上下文。
     */
    private Long parentId;
}
