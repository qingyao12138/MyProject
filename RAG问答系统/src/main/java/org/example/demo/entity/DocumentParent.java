package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 父块：检索以子块为单位，生成以父块为单位。
 * <p>
 * 子块切到 200~400 字是为了向量语义集中、召回准；但只把这 400 字交给模型，
 * 常出现「答得出材料、答不出地点」——答案被切在了块边界上。父块保存同一章节
 * （或无章节文档的同一段落簇）的完整正文，命中子块后整块取出来送模型。
 * <p>
 * 单独建表而不是给 document_chunks 加 level 列：检索层有十余条 SQL 直接查分块表，
 * 混进去要逐条加 level 过滤，漏一处父块就会被当正文召回。
 */
@Data
@TableName("document_parents")
public class DocumentParent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long documentId;

    /**
     * 文档内的先后次序，从 0 开始
     */
    private Integer parentIndex;

    /**
     * 父块正文，章节类文档以章节标题开头
     */
    private String content;

    /**
     * 章节标题，如「第六章 待遇保障」；段落类文档为空
     */
    private String chapter;

    /**
     * 本父块覆盖的第一个子块 ID，用于按区间回填子块的 parent_id
     */
    private Long firstChunkId;

    private Integer chunkCount;

    private Integer charCount;
}
