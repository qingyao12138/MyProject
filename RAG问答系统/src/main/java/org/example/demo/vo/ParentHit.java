package org.example.demo.vo;

import lombok.Data;

/**
 * 「子块 → 父块」的映射行。
 * <p>
 * 查询按子块 ID 出发，一次把父块正文带回来，避免逐条查父块造成 N+1。
 */
@Data
public class ParentHit {

    /**
     * 命中的子块 ID
     */
    private Long chunkId;

    private Long parentId;

    /**
     * 父块正文，章节类文档以章节标题开头
     */
    private String content;

    /**
     * 章节标题，如「第六章 待遇保障」；段落类文档为空
     */
    private String chapter;
}
