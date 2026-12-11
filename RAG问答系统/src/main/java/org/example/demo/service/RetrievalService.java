package org.example.demo.service;

import org.example.demo.vo.RetrievedChunk;
import org.example.demo.vo.RetrievalFilter;

import java.util.List;

/**
 * 混合检索服务：向量召回 + 关键词召回 → RRF 融合 → 特征重排
 */
public interface RetrievalService {

    /**
     * 对查询语句做混合检索，模式取配置文件中的设置
     *
     * @param query 已做指代补全的检索语句
     */
    RetrievalResult retrieve(String query);

    /**
     * 指定检索模式，用于 A/B 对比实验
     *
     * @param mode vector 表示纯向量，hybrid 表示混合检索，为空时取配置
     */
    RetrievalResult retrieve(String query, String mode);

    /**
     * 多查询检索：同一问题的多种说法分别召回后取并集，再做一次融合与重排。
     * <p>
     * 单句向量只覆盖提问措辞所在的那个语义邻域，用户换个说法就落到知识库的另一个区域。
     * 多路召回把邻域并起来，再用交叉编码重排统一裁决，召回率提升而排序质量不降。
     *
     * @param queries 检索语句，第一条为主查询：覆盖率打分、时间收敛、重排都以它为准
     */
    RetrievalResult retrieve(List<String> queries, String mode);

    /**
     * 带元数据过滤的检索：年份/来源条件下推进召回 SQL，召回在过滤后的文档子集内进行。
     * filter 为 null 或空时等价于 {@link #retrieve(List, String)}。
     */
    RetrievalResult retrieve(List<String> queries, String mode, RetrievalFilter filter);

    /**
     * 带元数据过滤与额外向量查询的检索。
     * <p>
     * {@code extraVectorQuery} 是 HyDE 生成的「假设答案」：它只作为一条额外的向量查询参与
     * 多路召回，不进关键词通道，也不参与覆盖率打分（覆盖率仍以主查询为准）。
     * 为 null 时与上一个重载完全等价。
     */
    RetrievalResult retrieve(List<String> queries, String mode, RetrievalFilter filter,
                             String extraVectorQuery);

    /**
     * 检索结果与过程指标，过程指标用于日志与实验对比
     *
     * @param chunks         重排后的分块，已按最终得分降序
     * @param costMs         检索总耗时
     * @param vectorHits     向量通道召回条数
     * @param keywordHits    关键词通道召回条数
     * @param summaryHits    摘要通道（文档级 → 文档内取块）召回条数
     * @param topVectorScore 候选中最高的向量相似度，用于拒答判定
     * @param topCoverage    候选中最高的关键词覆盖率（记录在日志与低置信判定辅助观察中）
     * @param terms          查询分词结果
     * @param hybrid         本次是否走了混合检索
     * @param reranked       本次是否由 bge-reranker 完成了重排
     */
    record RetrievalResult(List<RetrievedChunk> chunks,
                           long costMs,
                           int vectorHits,
                           int keywordHits,
                           int summaryHits,
                           double topVectorScore,
                           double topCoverage,
                           List<String> terms,
                           boolean hybrid,
                           boolean reranked) {
    }
}
