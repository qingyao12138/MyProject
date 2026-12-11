package org.example.demo.service;

import org.example.demo.enums.QueryComplexity;

/**
 * 问题复杂度判定：决定检索走多深。
 *
 * <p>纯规则、零模型调用。放在意图分流之后、检索之前，是这个系统"自适应检索"的第一道闸：
 * 简单问题不该为复杂问题才需要的通道和候选规模买单。
 */
public interface QueryComplexityService {

    /**
     * 判定问题复杂度。无法判定或开关关闭时返回 {@link QueryComplexity#MEDIUM}，
     * 即保持现有完整链路——分级失败必须退化成"和以前一样"，不能成为新的失败点。
     */
    QueryComplexity classify(String question);
}
