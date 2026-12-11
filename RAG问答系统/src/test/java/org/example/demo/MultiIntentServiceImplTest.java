package org.example.demo;

import org.example.demo.service.impl.MultiIntentServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 多意图拆解的纯函数测试。
 * <p>
 * 这里只测「不需要模型的判断逻辑」：
 * <ul>
 *   <li>预筛——漏判的代价是安静地只答一半，误判的代价只是一次小模型调用，所以宁可放宽；</li>
 *   <li>解析——模型输出经常带编号、引号、把原句抄回来，这些都必须被拦掉。</li>
 * </ul>
 * 真正的拆解质量靠人工抽测（见手册 12.7），不放进单测——模型输出不稳定，断言具体子问题等于在测模型。
 */
class MultiIntentServiceImplTest {

    @Nested
    @DisplayName("启发式预筛")
    class LooksCompound {

        @Test
        @DisplayName("单个问号且无并列标记 → 不拆")
        void singleQuestion() {
            assertFalse(MultiIntentServiceImpl.looksCompound("转专业需要什么条件？"));
            assertFalse(MultiIntentServiceImpl.looksCompound("一卡通丢了怎么补办"));
        }

        @Test
        @DisplayName("两个问号 → 拆")
        void twoMarks() {
            assertTrue(MultiIntentServiceImpl.looksCompound("转专业要什么条件？学费怎么算？"));
            // 中英文问号混用也要认
            assertTrue(MultiIntentServiceImpl.looksCompound("宿舍几点关门?周末能晚点吗？"));
        }

        @Test
        @DisplayName("并列标记词 → 拆")
        void markers() {
            assertTrue(MultiIntentServiceImpl.looksCompound("我想问助学金，另外住宿费能退吗"));
            assertTrue(MultiIntentServiceImpl.looksCompound("顺便问一下图书馆开放时间"));
            assertTrue(MultiIntentServiceImpl.looksCompound("报到需要带什么，以及能不能提前一天到"));
        }

        @Test
        @DisplayName("空值与空白不拆")
        void blank() {
            assertFalse(MultiIntentServiceImpl.looksCompound(null));
            assertFalse(MultiIntentServiceImpl.looksCompound("   "));
        }
    }

    @Nested
    @DisplayName("输出解析")
    class Parse {

        @Test
        @DisplayName("正常多行输出 → 按顺序拆出")
        void normal() {
            String text = "转专业需要什么条件\n转专业的学费怎么算";
            List<String> result = MultiIntentServiceImpl.parse(text, "转专业要什么条件，学费怎么算？", 3);
            assertEquals(2, result.size());
            assertEquals("转专业需要什么条件", result.get(0));
            assertEquals("转专业的学费怎么算", result.get(1));
        }

        @Test
        @DisplayName("SINGLE → 空列表（单意图）")
        void single() {
            assertTrue(MultiIntentServiceImpl.parse("SINGLE", "报到要带什么？", 3).isEmpty());
            // 模型有时会带解释，也要认出来
            assertTrue(MultiIntentServiceImpl.parse("SINGLE（只有一个诉求）", "报到要带什么？", 3).isEmpty());
        }

        @Test
        @DisplayName("带编号与引号 → 清洗掉")
        void noise() {
            String text = "1. 「转专业需要什么条件」\n2. 转专业的学费怎么算";
            List<String> result = MultiIntentServiceImpl.parse(text, "转专业要什么条件？学费呢？", 3);
            assertEquals(2, result.size());
            assertFalse(result.get(0).startsWith("1"));
        }

        @Test
        @DisplayName("只拆出一条 → 视为没拆（单条子问题会让召回偏移）")
        void onlyOne() {
            assertTrue(MultiIntentServiceImpl.parse("转专业需要什么条件", "转专业要什么条件？学费呢？", 3).isEmpty());
        }

        @Test
        @DisplayName("把原句抄回来 → 丢弃，不算子问题")
        void echoOriginal() {
            String question = "转专业要什么条件？学费怎么算？";
            assertTrue(MultiIntentServiceImpl.parse(question, question, 3).isEmpty());
        }

        @Test
        @DisplayName("超长与过短的行都丢弃")
        void lengthFilter() {
            String text = "材料？\n" + "很".repeat(60) + "\n转专业的学费怎么算";
            List<String> result = MultiIntentServiceImpl.parse(text, "转专业要什么条件？学费怎么算？", 3);
            assertTrue(result.isEmpty(), "过短、超长的行都被滤掉，只剩一条 → 视为没拆");
        }

        @Test
        @DisplayName("超过上限截断")
        void cap() {
            String text = "第一件事是什么情况\n第二件事是什么情况\n第三件事是什么情况\n第四件事是什么情况";
            assertEquals(3, MultiIntentServiceImpl.parse(text, "x？y？z？w？", 3).size());
        }

        @Test
        @DisplayName("空输出 → 空列表")
        void empty() {
            assertTrue(MultiIntentServiceImpl.parse(null, "问题？", 3).isEmpty());
            assertTrue(MultiIntentServiceImpl.parse("  ", "问题？", 3).isEmpty());
        }
    }
}
