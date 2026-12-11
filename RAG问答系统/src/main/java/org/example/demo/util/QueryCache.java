package org.example.demo.util;

import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 问答链路的查询缓存（检索结果 + 独立问题的答案）。
 * <p>
 * 真实使用里同一个问题会被反复问起——新生群里「补办校园卡要带什么」一天能出现十几次，
 * 而每次回答都要重新走一遍「向量召回 + 关键词召回 + 交叉编码重排」，其中重排单独就占 1~3 秒。
 * 这部分计算与提问者无关，完全可以复用。
 * <p>
 * 但缓存必须做得克制，否则省下的时间会变成错误答案：
 * <ul>
 *   <li><b>检索结果可以共享</b>：{@code retrieve(query, mode)} 的入参只有问句和模式，
 *       与用户身份无关，所以任何人问同一句话拿到的都该是同一批资料。</li>
 *   <li><b>答案不能随便共享</b>：同一句话，带着长期记忆的老生和刚注册的新生看到的答案
 *       应当不同，多轮追问里的「那要带什么材料」更是完全依赖上文。答案缓存只对
 *       「无历史、无记忆、不含人称代词」的独立问题生效，判定在 RagServiceImpl 里做。</li>
 *   <li><b>知识库一变就作废</b>：分块被删掉后缓存里还留着它的 ID，回答就会引用不存在的出处。
 *       知识库的写操作都要清空缓存。</li>
 * </ul>
 * 单机部署用的是进程内 LRU + 每条独立 TTL，不引第三方缓存依赖；条目数上限按
 * 「一次问答最多产生 16 个候选块」估算，几百条足够覆盖真实问题量级。
 */
@Slf4j
@Component
public class QueryCache {

    /**
     * 检索结果前缀，与答案共用一个 LRU，靠前缀区分用途
     */
    private static final String RETRIEVAL = "R:";

    /**
     * 答案前缀
     */
    private static final String ANSWER = "A:";

    /**
     * 与提问无关的统计量前缀（如可检索分块总数）
     */
    private static final String STAT = "S:";

    private final Map<String, Entry> store;

    /**
     * 词项 df 单独放一张表。
     * <p>
     * 「申请」「材料」「时间」这类词在几乎每个问题里都会出现，df 每次都要拿 10 万分块
     * 顺序扫一遍才算得出来（实测 200ms 左右），而同一个词的 df 在两次重建索引之间是常数。
     * 不跟检索结果共用一张 LRU：词表条目数天然比问题多一个量级，混在一起会把检索结果挤光。
     */
    private final Map<String, Entry> termStore;

    /**
     * 命中/未命中计数。只统计「检索结果」和「答案」两类对外查询，
     * 不含 df 词表与内部统计量——后两者是派生数据，算进来会把命中率抬得虚高。
     * 进程内累计，重启归零；系统状态页展示的就是本次启动以来的真实比例。
     */
    private final AtomicLong hits = new AtomicLong();

    private final AtomicLong misses = new AtomicLong();

    /**
     * 条目上限取 {@code rag.cache.max-entries}，配 0 或负数时按 16 兜底
     */
    public QueryCache(RagProperties properties) {
        int cap = Math.max(properties.getCache().getMaxEntries(), 16);
        // accessOrder=true：按最近使用排序，淘汰最久没被访问的那条
        this.store = new LinkedHashMap<>(cap, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
                return size() > cap;
            }
        };
        // 词项按 8 倍容量兜底，中文两字词的高频部分几千条足够覆盖
        int termCap = Math.max(cap * 8, 2048);
        this.termStore = new LinkedHashMap<>(termCap, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
                return size() > termCap;
            }
        };
    }

    /**
     * 缓存键：模式 + 规范化后的问句。
     * <p>
     * 规范化只做「不该影响语义」的清理：全角空格、换行、结尾标点、大小写。
     * 不做同义词归并——「补办」和「挂失」是两个问题，混成一个会答错。
     */
    public static String key(String mode, String query) {
        String normalized = query == null ? "" : query
                .replaceAll("[\\s\\u3000]+", "")
                .replaceAll("[?？。！!，,；;：:]+$", "")
                .toLowerCase();
        return (mode == null || mode.isBlank() ? "default" : mode.trim().toLowerCase()) + "|" + normalized;
    }

    @SuppressWarnings("unchecked")
    private synchronized <T> T get(String key) {
        Entry entry = store.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt < System.currentTimeMillis()) {
            store.remove(key);
            return null;
        }
        return (T) entry.value;
    }

    /**
     * 取检索结果，未命中返回 null
     */
    public <T> T getRetrieval(String mode, String query) {
        T value = get(RETRIEVAL + key(mode, query));
        countHitOrMiss(value != null);
        return value;
    }

    /**
     * 取答案，未命中返回 null
     */
    public String getAnswer(String mode, String query) {
        String value = get(ANSWER + key(mode, query));
        countHitOrMiss(value != null);
        return value;
    }

    private void countHitOrMiss(boolean hit) {
        if (hit) {
            hits.incrementAndGet();
        } else {
            misses.incrementAndGet();
        }
    }

    /**
     * 缓存运行统计，供系统状态页展示。
     * hitRate 保留一位小数（0~100），分母为 0 时返回 0 而不是 NaN。
     */
    public Map<String, Object> stats() {
        long h = hits.get();
        long m = misses.get();
        long total = h + m;
        double rate = total == 0 ? 0 : Math.round(h * 1000.0 / total) / 10.0;

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("hits", h);
        map.put("misses", m);
        map.put("hitRate", rate);
        map.put("entries", size());
        return map;
    }

    public void putRetrieval(String mode, String query, Object value, int ttlSeconds) {
        put(RETRIEVAL + key(mode, query), value, ttlSeconds);
    }

    public void putAnswer(String mode, String query, String answer, int ttlSeconds) {
        put(ANSWER + key(mode, query), answer, ttlSeconds);
    }

    /**
     * 取与查询无关的统计量。
     * <p>
     * 可检索分块总数要关联 documents 过滤 status/deleted，十万级分块上是一次全表计数，
     * 实测 150ms 左右，却对每次问答都是同一个数——它只在知识库变更时才变。
     */
    public Integer getStat(String name) {
        Object value = get(STAT + name);
        return value instanceof Integer number ? number : null;
    }

    public void putStat(String name, int value, int ttlSeconds) {
        put(STAT + name, value, ttlSeconds);
    }

    /**
     * 取某个词项的 df（出现在多少个可检索分块里），未命中返回 null。
     * <p>
     * 和 {@link #getStat} 的区别：那个是「全库只有一个」的标量，这个是「每个词一个」的字典，
     * 所以单独一张表、单独一套上限。缓存值依赖「知识库内容不变」，
     * 重建索引或增删文档时随 {@link #clear()} 一起作废。
     */
    /**
     * 取词项 df。
     * <p>
     * <b>必须 synchronized</b>：termStore 是 accessOrder=true 的 LinkedHashMap，
     * 它的 get() 会把节点移到链表尾部——这是结构性修改。computeIdf 在虚拟线程池里
     * 并发调用本方法，不加锁会让链表成环，表现为某次检索突然 CPU 100% 卡死且极难复现。
     */
    public synchronized Integer getDf(String term) {
        if (term == null || term.isEmpty()) {
            return null;
        }
        Entry entry = termStore.get(term);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt < System.currentTimeMillis()) {
            termStore.remove(term);
            return null;
        }
        return entry.value instanceof Integer number ? number : null;
    }

    public synchronized void putDf(String term, int df, int ttlSeconds) {
        if (term == null || term.isEmpty() || ttlSeconds <= 0) {
            return;
        }
        termStore.put(term, new Entry(df, System.currentTimeMillis() + ttlSeconds * 1000L));
    }

    private synchronized void put(String key, Object value, int ttlSeconds) {
        if (value == null || ttlSeconds <= 0) {
            return;
        }
        store.put(key, new Entry(value, System.currentTimeMillis() + ttlSeconds * 1000L));
    }

    /**
     * 清空。知识库增删改后必须调用，否则缓存里还留着已经不存在的分块 ID
     */
    public synchronized int clear() {
        int size = store.size() + termStore.size();
        store.clear();
        termStore.clear();
        if (size > 0) {
            log.info("查询缓存已清空，丢弃 {} 条", size);
        }
        return size;
    }

    public synchronized int size() {
        return store.size() + termStore.size();
    }

    private record Entry(Object value, long expiresAt) {
    }
}
