package org.example.demo;

import org.example.demo.config.RagProperties;
import org.example.demo.util.QueryCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 查询缓存的白盒测试。
 * <p>
 * 缓存是「省时间」的组件，一旦出错却是最难受的那种错：不报错、不降级，
 * 只是答案悄悄变旧。所以这里主要盯三件事：
 * <ul>
 *   <li>知识库写操作调用的 {@link QueryCache#clear()} 必须把词项表也清掉——</li>
 *   <li>df 与检索结果不能互相挤占容量（词项多一个量级，混在一起会把检索结果挤光）；</li>
 *   <li>过期条目要真的取不到。</li>
 * </ul>
 */
class QueryCacheTest {

    private RagProperties properties;
    private QueryCache cache;

    @BeforeEach
    void setUp() {
        properties = new RagProperties();
        properties.getCache().setMaxEntries(16);
        cache = new QueryCache(properties);
    }

    @Nested
    @DisplayName("词项 df 缓存")
    class TermFrequency {

        @Test
        @DisplayName("存进去能取出来")
        void putAndGet() {
            cache.putDf("奖学金", 1200, 300);
            assertEquals(1200, cache.getDf("奖学金"));
        }

        @Test
        @DisplayName("没存过的词返回 null，交给调用方去查库")
        void missReturnsNull() {
            assertNull(cache.getDf("从没出现过的词"));
        }

        @Test
        @DisplayName("df=0 也要能缓存：库里没有的词不能每次都重扫全表")
        void zeroIsCached() {
            cache.putDf("火星留学", 0, 300);
            assertEquals(0, cache.getDf("火星留学"), "0 与 null 必须区分：0 是「查过，确实没有」");
        }

        @Test
        @DisplayName("过期后取不到")
        void expires() throws Exception {
            cache.putDf("临时词", 42, 0);
            assertNull(cache.getDf("临时词"), "TTL<=0 时不应写入");
        }

        @Test
        @DisplayName("空词不写入，避免键为空的脏数据")
        void blankTermIgnored() {
            cache.putDf("", 1, 300);
            assertNull(cache.getDf(""));
        }
    }

    @Nested
    @DisplayName("容量与隔离")
    class Capacity {

        @Test
        @DisplayName("词项表与检索结果分开计数，词项不会挤掉检索结果")
        void termStoreDoesNotEvictRetrieval() {
            cache.putRetrieval(null, "补办校园卡要什么材料", "检索结果A", 300);
            // 塞满远超 maxEntries 的词项（词项表容量是它的 8 倍，也不该影响检索那半边）
            for (int i = 0; i < 40; i++) {
                cache.putDf("词" + i, i, 300);
            }
            assertEquals("检索结果A", cache.getRetrieval(null, "补办校园卡要什么材料"),
                    "检索结果被词项挤掉了：df 缓存条目数天然比问题多一个量级");
        }

        @Test
        @DisplayName("clear 同时清空两半：索引重建后所有词的 df 都变了")
        void clearWipesBothHalves() {
            cache.putRetrieval(null, "图书馆开放时间", "结果", 300);
            cache.putDf("图书馆", 800, 300);

            int cleared = cache.clear();

            assertNull(cache.getRetrieval(null, "图书馆开放时间"));
            assertNull(cache.getDf("图书馆"), "clear 之后还留着旧 df，IDF 会算错");
            assertEquals(2, cleared);
        }
    }

    @Nested
    @DisplayName("检索结果键归一化")
    class RetrievalKey {

        @Test
        @DisplayName("空格、结尾标点、大小写不影响命中")
        void normalization() {
            cache.putRetrieval(null, "补办校园卡要带什么？", "结果", 300);
            assertEquals("结果", cache.getRetrieval(null, "补办 校园卡 要带什么"));
        }

        @Test
        @DisplayName("不同模式互不串味")
        void modeIsolation() {
            cache.putRetrieval("hybrid", "转专业条件", "混合结果", 300);
            assertNull(cache.getRetrieval("vector", "转专业条件"));
        }

        @Test
        @DisplayName("不改写语义：补办与挂失是两个问题")
        void doesNotMergeSynonyms() {
            cache.putRetrieval(null, "补办校园卡", "补办答案", 300);
            assertNull(cache.getRetrieval(null, "挂失校园卡"),
                    "同义词归并会答错问题，缓存键只做无语文义清理");
        }
    }
}
