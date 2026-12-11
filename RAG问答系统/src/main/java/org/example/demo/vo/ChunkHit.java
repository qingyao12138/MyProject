package org.example.demo.vo;

import lombok.Data;

/**
 * 单路检索（向量或关键词）返回的原始命中块
 */
@Data
public class ChunkHit {

    private Long id;

    private Long documentId;

    private String content;

    private Integer pageNum;

    /**
     * 该通道的打分：向量通道为余弦相似度，关键词通道为命中词项数
     */
    private Double score;
}
