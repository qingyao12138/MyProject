package org.example.demo.vo;

import lombok.Data;

/**
 * 混合检索融合、重排之后的候选块
 */
@Data
public class RetrievedChunk {

    private Long chunkId;

    private Long documentId;

    private String content;

    private Integer pageNum;

    /**
     * 向量余弦相似度，0~1，未命中向量通道时为 0
     */
    private double vectorScore;

    /**
     * 查询词的加权覆盖率（含饱和词频），0~1，未命中关键词通道时为 0
     */
    private double keywordScore;

    /**
     * 相邻词共现比例，近似衡量短语命中程度，0~1
     */
    private double phraseScore;

    /**
     * 所属文档的可读标题（文件名去掉扩展名与去重后缀），供标题打分与重排使用
     */
    private String title;

    /**
     * 查询词在标题里的加权覆盖率，0~1
     */
    private double titleScore;

    /**
     * RRF 融合分，仅用于融合阶段排序
     */
    private double fusedScore;

    /**
     * 重排后的最终得分，决定送入大模型的分块
     */
    private double finalScore;

    /**
     * bge-reranker 交叉编码打分，0~1；未启用或服务不可用时为 null
     */
    private Double rerankScore;

    /**
     * 在向量通道中的名次，1 开始；0 表示未召回
     */
    private int vectorRank;

    /**
     * 在关键词通道中的名次，1 开始；0 表示未召回
     */
    private int keywordRank;

    /**
     * 在标题通道中的名次，1 开始；0 表示未召回
     */
    private int titleRank;

    /**
     * 在摘要通道（文档级粗筛 → 文档内取块）中的名次，1 开始；0 表示未召回
     */
    private int summaryRank;

    /**
     * 所属文档的摘要相似度，只在该块由摘要通道召回时有值，用于日志与实验分析
     */
    private double summaryScore;
}
