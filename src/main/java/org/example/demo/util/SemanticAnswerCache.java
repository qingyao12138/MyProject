package org.example.demo.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 语义答案缓存：字面不同、意思相同的问题复用同一份答案。
 * <p>
 * 现有的 {@link QueryCache} 只认「原文完全一致」的 key，校园场景里同一件事有无数种问法
 * （「图书馆几点开门」「图书馆开放时间」「图书馆什么时候开馆」），精确缓存命中率很低。
 * 压测里 92 个请求命中 0 次，等于这块优化没兑现。
 * <p>
 * 做法：把问题的 embedding 存下来，新问题算出向量后与已有条目比余弦，
 * 相似度足够高且来源文档一致，就直接返回缓存答案，跳过整条检索 + 生成链路（约 20 秒）。
 * <p>
 * <b>为什么要求来源文档一致</b>：答案里带 [1][2] 这类引用编号，如果来源集合不同，
 * 编号会指到别的文档上。宁可不命中，也不能返回一个引用错位的答案。
 * <p>
 * 代价：未命中时多一次 embedding（约 50~100ms），相对 20 秒的生成可以忽略。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SemanticAnswerCache {

    private final RagProperties properties;

    /** 超过这个相似度才认为「问的是同一件事」 */
    private double threshold() {
        return properties.getCache().getSemanticThreshold();
    }

    private boolean enabled() {
        RagProperties.Cache config = properties.getCache();
        return config.isEnabled() && config.isSemanticEnabled();
    }

    private int maxEntries() {
        return Math.max(32, properties.getCache().getSemanticMaxEntries());
    }

    private int ttlSeconds() {
        return Math.max(30, properties.getCache().getSemanticTtlSeconds());
    }

    /**
     * accessOrder=true 的 LRU：命中即移到队尾，满了淘汰最久没用的
     */
    private final Map<String, Entry> store = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
            return size() > maxEntries();
        }
    };

    /**
     * 缓存条目
     *
     * @param mode        检索模式，hybrid 与 vector 的结果不能混用
     * @param question    原始问题，只用于日志与排障
     * @param vector      问题向量
     * @param answer      生成的答案
     * @param documentIds 答案引用的文档集合，命中时要求完全一致
     * @param expiresAt   过期时间戳
     */
    private record Entry(String mode, String question, float[] vector,
                         String answer, Set<Long> documentIds, long expiresAt) {
    }

    /**
     * 查语义缓存
     *
     * @param mode        当前检索模式
     * @param vector      当前问题的向量；为 null 表示没算（例如追问、思考模式）
     * @param documentIds 本次检索命中的文档集合
     * @return 命中时返回缓存的答案，否则 null
     */
    public synchronized String lookup(String mode, float[] vector, Set<Long> documentIds) {
        if (!enabled() || vector == null || vector.length == 0) {
            return null;
        }
        long now = System.currentTimeMillis();
        String bestAnswer = null;
        double bestScore = 0;
        String bestQuestion = null;

        for (Entry entry : store.values()) {
            if (entry.expiresAt() < now || !entry.mode().equals(mode)) {
                continue;
            }
            // 来源必须完全一致，否则 [1][2] 会指错文档
            if (!entry.documentIds().equals(documentIds)) {
                continue;
            }
            double score = cosine(vector, entry.vector());
            if (score >= threshold() && score > bestScore) {
                bestScore = score;
                bestAnswer = entry.answer();
                bestQuestion = entry.question();
            }
        }

        if (bestAnswer != null) {
            log.info("语义缓存命中（相似度 {}）：{} ≈ 本次提问", String.format("%.3f", bestScore),
                    abbreviate(bestQuestion));
        }
        return bestAnswer;
    }

    /**
     * 写入语义缓存
     */
    public synchronized void put(String mode, String question, float[] vector,
                                 String answer, Set<Long> documentIds) {
        if (!enabled() || vector == null || vector.length == 0
                || answer == null || answer.isBlank() || documentIds == null) {
            return;
        }
        String key = mode + "|" + normalize(question);
        store.put(key, new Entry(mode, question, vector, answer,
                Set.copyOf(documentIds), System.currentTimeMillis() + ttlSeconds() * 1000L));
    }

    public synchronized void clear() {
        store.clear();
    }

    public synchronized Map<String, Object> stats() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("entries", store.size());
        map.put("threshold", threshold());
        map.put("enabled", enabled());
        return map;
    }

    private static String normalize(String question) {
        return question == null ? "" : question.replaceAll("\\s+", "").trim();
    }

    private static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            return 0;
        }
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return na == 0 || nb == 0 ? 0 : dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    private static String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= 24 ? text : text.substring(0, 24) + "…";
    }
}
