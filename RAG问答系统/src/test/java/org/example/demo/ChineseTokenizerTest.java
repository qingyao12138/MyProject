package org.example.demo;

import org.example.demo.util.ChineseTokenizer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 分词器的白盒测试。
 * <p>
 * 这个类同时服务两条链路，两侧要求恰好相反，所以测试分成两组：
 * <ul>
 *   <li>{@link ChineseTokenizer#indexText} 是索引侧，要求「不漏词、不重叠、能落进 tsvector」；</li>
 *   <li>{@link ChineseTokenizer#terms} 是查询侧，要求「去掉疑问词、留下有信息量的词」。</li>
 * </ul>
 * 两侧的切词模式一旦改错（比如索引用 SEARCH 模式），召回不会报错，只会悄悄变差——
 * 所以这里的断言盯的是「切出来的词长什么样」，不是「切了几个」。
 */
class ChineseTokenizerTest {

    private static ChineseTokenizer tokenizer;

    @BeforeAll
    static void setUp() {
        // jieba 首次加载词典约 1 秒，整个测试类共用一份
        tokenizer = new ChineseTokenizer();
    }

    @Nested
    @DisplayName("索引侧：切词后要能直接喂给 to_tsvector")
    class IndexText {

        @Test
        @DisplayName("标点替换为分隔符，不进入词表")
        void punctuationBecomesSeparator() {
            String text = tokenizer.indexText("补办校园卡，需要身份证。工本费20元。");
            assertFalse(text.contains("，"));
            assertFalse(text.contains("。"));
            assertTrue(text.contains("校园卡"), "实体词应完整保留：" + text);
            assertTrue(text.contains("身份证"), "实体词应完整保留：" + text);
        }

        @Test
        @DisplayName("中文单字被丢弃，数字与字母保留")
        void dropsSingleCharButKeepsDigits() {
            String text = tokenizer.indexText("卡 的 了 20 8:00 A4");
            // 单字中文没有区分度，留着只会把每个块的 lexeme 数量翻倍
            assertFalse(List.of(text.split(" ")).contains("卡"));
            assertFalse(List.of(text.split(" ")).contains("的"));
            assertTrue(text.contains("20"));
            assertTrue(text.toLowerCase().contains("a4"));
        }

        @Test
        @DisplayName("重复词只保留一份")
        void deduplicates() {
            String text = tokenizer.indexText("奖学金 奖学金 奖学金 申请");
            long count = List.of(text.split(" ")).stream().filter("奖学金"::equals).count();
            assertEquals(1, count, "同一个词重复出现会让 tsvector 位置信息变长却没有收益：" + text);
        }

        @Test
        @DisplayName("空串与 null 返回空串，不抛异常")
        void blankInput() {
            assertEquals("", tokenizer.indexText(null));
            assertEquals("", tokenizer.indexText("   "));
            assertEquals("", tokenizer.indexText("，。！？"));
        }

        @Test
        @DisplayName("全文标点不应残留，否则 tsvector 里会出现奇怪 lexeme")
        void noPunctuationLeft() {
            String text = tokenizer.indexText("《咸阳师范学院》学生手册（2024版）");
            assertFalse(text.contains("《"));
            assertFalse(text.contains("）"));
            assertFalse(text.isBlank());
        }
    }

    @Nested
    @DisplayName("查询侧：抽词要点在「有信息量」")
    class QueryTerms {

        @Test
        @DisplayName("疑问词与虚词被过滤")
        void stopWordsRemoved() {
            List<String> terms = tokenizer.terms("补办校园卡需要什么材料？");
            assertTrue(terms.contains("校园卡"), "实体词丢了：" + terms);
            assertFalse(terms.contains("什么"), "疑问词不该参与打分：" + terms);
            assertFalse(terms.contains("需要"), "虚词不该参与打分：" + terms);
        }

        @Test
        @DisplayName("被长词包含的短词会被丢弃")
        void coveredShorterWordsDropped() {
            List<String> terms = tokenizer.terms("国家奖学金评审办法");
            // 「奖学金」如果和「国家奖学金」同时出现，短词没有独立信息量
            if (terms.contains("国家奖学金") && terms.contains("奖学金")) {
                fail("短词应被长词覆盖：" + terms);
            }
            assertTrue(terms.stream().anyMatch(term -> term.contains("奖学金")), terms.toString());
        }

        @Test
        @DisplayName("词项数量有上限，避免覆盖率被稀释")
        void cappedTermCount() {
            List<String> terms = tokenizer.terms(
                    "咸阳师范学院 计算机学院 学生 转专业 申请 条件 时间 地点 材料 流程 要求 说明 附件");
            assertTrue(terms.size() <= 12, "词项过多：" + terms);
        }

        @Test
        @DisplayName("空输入返回空列表")
        void blankQuery() {
            assertTrue(tokenizer.terms("").isEmpty());
            assertTrue(tokenizer.terms(null).isEmpty());
        }
    }

    @Nested
    @DisplayName("tsquery 构造")
    class TsQuery {

        @Test
        @DisplayName("每个词加前缀匹配，用 & 连接")
        void prefixAndConjunction() {
            String query = tokenizer.toTsQuery(List.of("校园卡", "补办"));
            assertEquals("校园卡:* & 补办:*", query);
        }

        @Test
        @DisplayName("前缀匹配让「申请」能命中索引里的「申请表」")
        void prefixMatchesLongerLexeme() {
            // 这是索引侧用精确模式、查询侧逐步加前缀的原因：两侧切法不必一致
            assertTrue(tokenizer.toTsQuery(List.of("申请")).endsWith(":*"));
        }

        @Test
        @DisplayName("tsquery 语法字符被转义，不破坏表达式")
        void escapesSyntaxCharacters() {
            String query = tokenizer.toTsQuery(List.of("a&b"));
            assertTrue(query.contains("\\&"), "含 & 的词必须转义，否则整条 SQL 报错：" + query);
        }

        @Test
        @DisplayName("空词表返回空串，由调用方决定跳过这一路召回")
        void emptyTerms() {
            assertEquals("", tokenizer.toTsQuery(List.of()));
            assertEquals("", tokenizer.toTsQuery(null));
            assertEquals("", tokenizer.toTsQuery(List.of("  ", "")));
        }
    }
}
