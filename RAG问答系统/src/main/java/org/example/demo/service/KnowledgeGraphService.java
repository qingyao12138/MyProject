package org.example.demo.service;

import java.util.Map;

/**
 * 校园轻量知识图谱。
 *
 * <p>职责边界：只负责「从结构化数据建图」和「按问句取一跳关联」，不负责生成答案。
 * 它是检索的补充通道——向量检索找不到、但图上有关联的问题（多跳问题）由它兜住。
 */
public interface KnowledgeGraphService {

    /**
     * 全量重建图谱：清空后从部门表、导航表、文档归属、课表 CSV 重新灌入。
     *
     * @return 实体数、关系数、各类型分布
     */
    Map<String, Object> rebuild();

    /** 图谱现状：实体按类型、关系按类型计数 */
    Map<String, Object> stats();

    /**
     * 为问句生成图谱上下文；没有命中任何实体或关系时返回 null。
     * <p>
     * 返回的是一段可直接拼进 prompt 的事实清单，不含任何模型生成内容。
     */
    String contextFor(String question);

    /**
     * 调试用：把匹配到的实体、关系与最终上下文一起返回，便于排查「为什么没命中」。
     */
    Map<String, Object> explain(String question);
}
