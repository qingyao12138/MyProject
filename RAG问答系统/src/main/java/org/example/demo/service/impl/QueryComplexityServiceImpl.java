package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.example.demo.enums.QueryComplexity;
import org.example.demo.service.QueryComplexityService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 基于规则的复杂度判定。
 *
 * <p>三条判据，从强到弱：
 * <ol>
 *   <li><b>多诉求标记</b>——「分别 / 对比 / 区别 / 以及 / 还有」这些词一出现，
 *       基本就是两件以上的事，交给完整链路；</li>
 *   <li><b>多个疑问点</b>——两个以上「什么 / 怎么 / 哪 / 多少」或两个以上问号，
 *       即使没有并列词也往往是复合提问；</li>
 *   <li><b>长度与分句</b>——长问句、带逗号分号的，通常限定条件多，需要更全的召回。</li>
 * </ol>
 * 都不满足且足够短，才判 LOW。判 HIGH 是"多花一点算力"，判 LOW 才是"敢省"，
 * 所以阈值偏向保守：宁可把一部分中等问题留在 MEDIUM，也不把复杂问题误判成简单。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueryComplexityServiceImpl implements QueryComplexityService {

    /** 多诉求/比较/列举标记：出现即判 HIGH */
    private static final List<String> COMPLEX_MARKERS = List.of(
            "分别", "各自", "对比", "比较", "区别", "差异", "不同", "以及", "还有",
            "同时", "另外", "此外", "除了", "分别要", "各要", "都有哪些");

    /** 疑问词：单句里出现两个及以上，认为问了不止一件事 */
    private static final List<String> QUESTION_WORDS = List.of(
            "什么", "怎么", "如何", "多少", "几点", "多久", "几天", "哪", "是否",
            "能不能", "可不可以", "为什么");

    private final RagProperties properties;

    @Override
    public QueryComplexity classify(String question) {
        RagProperties.Adaptive config = properties.getAdaptive();
        if (!config.isEnabled() || question == null || question.isBlank()) {
            return QueryComplexity.MEDIUM;
        }
        String q = question.trim();
        int length = q.length();

        // 1. 并列/比较标记：最强信号
        for (String marker : COMPLEX_MARKERS) {
            if (q.contains(marker)) {
                return QueryComplexity.HIGH;
            }
        }

        // 2. 多个疑问点：两个以上不同疑问词，或两个以上问号
        if (questionMarks(q) >= 2 || distinctQuestionWords(q) >= 2) {
            return QueryComplexity.HIGH;
        }

        // 3. 长问句：限定条件多半不少
        if (length >= config.getComplexMinChars()) {
            return QueryComplexity.HIGH;
        }

        // 4. 短、单分句、单诉求，才走轻链路
        boolean multiClause = q.contains("，") || q.contains(",") || q.contains("；") || q.contains(";");
        if (!multiClause && length <= config.getSimpleMaxChars()) {
            return QueryComplexity.LOW;
        }

        return QueryComplexity.MEDIUM;
    }

    private int questionMarks(String q) {
        int count = 0;
        for (char c : q.toCharArray()) {
            if (c == '？' || c == '?') {
                count++;
            }
        }
        return count;
    }

    private int distinctQuestionWords(String q) {
        int count = 0;
        for (String word : QUESTION_WORDS) {
            if (q.contains(word)) {
                count++;
            }
        }
        return count;
    }
}
