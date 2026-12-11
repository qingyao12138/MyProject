package org.example.demo;

import org.example.demo.entity.Navigation;
import org.example.demo.enums.IntentType;
import org.example.demo.service.impl.IntentServiceImpl;
import org.example.demo.util.ChineseTokenizer;
import org.example.demo.vo.IntentRoute;
import org.example.demo.vo.NavigationVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/**
 * 意图路由白盒测试。
 * <p>
 * 用 Mockito 把分词器与导航查询替换为可控桩，隔离数据库，
 * 从而能逐条验证判定顺序（寒暄 → 导航 → 知识问答）与阈值分支。
 * <p>
 * 覆盖点：
 * 1. 空问题的短路；
 * 2. 四类寒暄（能力询问、问候、致谢、告别）及其"残留长度"门槛；
 * 3. 导航覆盖率阈值 0.6 的通过与不通过；
 * 4. 命中导航但含细节追问词时回退到知识问答（阈值调整 D09 的回归用例）。
 */
@ExtendWith(MockitoExtension.class)
class IntentServiceImplTest {

    @Mock
    private ChineseTokenizer tokenizer;

    @Mock
    private org.example.demo.mapper.NavigationMapper navigationMapper;

    private IntentServiceImpl service;

    /** 构造一条导航条目 */
    private Navigation nav(Long id, String title) {
        Navigation n = new Navigation();
        n.setId(id);
        n.setTitle(title);
        n.setSteps("步骤一\n步骤二");
        n.setDepartment("测试部门");
        return n;
    }

    @BeforeEach
    void setUp() {
        service = new IntentServiceImpl(navigationMapper, tokenizer);
    }

    /**
     * 模拟词表：把句子中出现的词切出来，等价于"标题里有几个词就在问题里找几个词"。
     * 比"整串当一个词"更接近真实分词语义——阈值判定依赖的是词级覆盖率。
     */
    private static final List<String> VOCAB = List.of(
            "补办", "校园卡", "宿舍", "报修", "挂失", "奖学金", "申请", "条件",
            "多少钱", "要多久", "电话", "材料", "收费标准");

    /** 让分词桩返回句子中命中的词表词 */
    private void stubTokenizer() {
        when(tokenizer.terms(any(String.class)))
                .thenAnswer(inv -> {
                    String s = inv.getArgument(0, String.class);
                    return VOCAB.stream().filter(s::contains).distinct().toList();
                });
    }

    private void stubNavigations(Navigation... items) {
        when(navigationMapper.selectList(any())).thenReturn(List.of(items));
    }

    // ------------------------------------------------------------------
    @Test
    @DisplayName("空问题短路为寒暄")
    void nullAndBlankQuestion() {
        assertEquals(IntentType.CHITCHAT, service.route(null).getIntent());
        assertEquals(IntentType.CHITCHAT, service.route("").getIntent());
        assertEquals(IntentType.CHITCHAT, service.route("   ").getIntent());
        assertNotNull(service.route(null).getReason());
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("寒暄识别")
    class Chitchat {

        @Test
        @DisplayName("能力询问命中后不再往下走")
        void capability() {
            IntentRoute r = service.route("你能做什么");
            assertEquals(IntentType.CHITCHAT, r.getIntent());
            assertNotNull(r.getReply());
            assertTrue(r.getReply().contains("校园智能助手"));
        }

        @Test
        @DisplayName("纯问候命中寒暄")
        void pureGreeting() {
            IntentRoute r = service.route("你好");
            assertEquals(IntentType.CHITCHAT, r.getIntent());
            assertNotNull(r.getReply());
        }

        @Test
        @DisplayName("纯致谢与告别命中寒暄")
        void thanksAndFarewell() {
            assertEquals(IntentType.CHITCHAT, service.route("谢谢你").getIntent());
            assertEquals(IntentType.CHITCHAT, service.route("再见").getIntent());
        }

        @Test
        @DisplayName("问候后还跟着别的内容，不算寒暄")
        void greetingWithExtraContent() {
            // "你好" 后残留超过 2 个字，应放行到后续规则
            stubTokenizer();
            stubNavigations(nav(1L, "补办校园卡"));
            IntentRoute r = service.route("你好，请问校园卡怎么补办");
            assertNotEquals(IntentType.CHITCHAT, r.getIntent());
        }

        @Test
        @DisplayName("致谢门槛比问候宽一个字")
        void thanksThreshold() {
            // 残留 3 字以内仍算致谢
            assertEquals(IntentType.CHITCHAT, service.route("谢谢你啦").getIntent());
            // 残留超过 3 字不算
            assertNotEquals(IntentType.CHITCHAT, service.route("谢谢你的详细解答同学").getIntent());
        }

        @Test
        @DisplayName("大小写与标点不影响识别")
        void caseAndPunctuation() {
            assertEquals(IntentType.CHITCHAT, service.route("Hello!").getIntent());
            assertEquals(IntentType.CHITCHAT, service.route("在吗？").getIntent());
        }

        @Test
        @DisplayName("寒暄意图不产生导航条目")
        void chitchatHasNoNavigation() {
            assertNull(service.route("你好").getNavigation());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("导航匹配")
    class NavigationMatch {

        @BeforeEach
        void stub() {
            // 只桩分词；导航数据由各用例自己提供，避免桩被覆盖触发 strict-stubs 报错
            stubTokenizer();
            stubNavigations(nav(1L, "补办校园卡"), nav(2L, "宿舍报修"));
        }

        @Test
        @DisplayName("覆盖率达标判为导航意图")
        void aboveThreshold() {
            IntentRoute r = service.route("补办校园卡");
            assertEquals(IntentType.NAVIGATION, r.getIntent());
            assertNotNull(r.getNavigation());
            assertEquals("补办校园卡", r.getNavigation().getTitle());
            assertEquals(1.0, r.getScore());
            assertTrue(r.getReason().contains("覆盖率"));
        }

        @Test
        @DisplayName("覆盖率不足阈值时交给知识问答")
        void belowThreshold() {
            // 「校园卡」一词命中标题「补办校园卡」的一半，覆盖率 0.5 低于 0.6 阈值。
            // 这正是 D09 的场景：「校园卡丢了怎么挂失」不应被导向「补办校园卡」。
            IntentRoute r = service.route("校园卡丢了怎么挂失");
            assertEquals(IntentType.KNOWLEDGE, r.getIntent());
            assertNull(r.getNavigation());
        }

        @Test
        @DisplayName("导航意图带上步骤与部门")
        void navigationFields() {
            IntentRoute r = service.route("宿舍报修");
            assertEquals(IntentType.NAVIGATION, r.getIntent());
            assertEquals("测试部门", r.getNavigation().getDepartment());
            assertNotNull(r.getNavigation().getSteps());
        }

        @Test
        @DisplayName("命中导航但同时问具体条款，回退知识问答")
        void detailWordOverridesNavigation() {
            // 这是阈值调整 D09 的回归用例：两个词的标题命中一个只得 0.5，
            // 但这里标题整体命中，靠细节词"多少钱"回退
            IntentRoute r = service.route("补办校园卡多少钱");
            assertEquals(IntentType.KNOWLEDGE, r.getIntent());
            assertTrue(r.getReason().contains("细节追问词"));
        }

        @Test
        @DisplayName("细节词覆盖金额、时限、材料、地点等类别")
        void variousDetailWords() {
            for (String q : new String[]{"补办校园卡要多久", "宿舍报修需要什么材料",
                    "补办校园卡的电话", "宿舍报修收费标准"}) {
                assertEquals(IntentType.KNOWLEDGE, service.route(q).getIntent(),
                        "应当回退到知识问答: " + q);
            }
        }

        @Test
        @DisplayName("没有导航数据时直接走知识问答")
        void emptyNavigationTable() {
            // 覆盖空表分支：selectList 返回空列表
            stubNavigations();
            IntentRoute r = service.route("补办校园卡");
            assertEquals(IntentType.KNOWLEDGE, r.getIntent());
            assertEquals("未命中寒暄与导航规则", r.getReason());
        }

        @Test
        @DisplayName("多个导航取覆盖率最高的一条")
        void picksBestCoverage() {
            // 问题同时含「校园卡」与「补办」两个词，与标题 1 完全重合；
            // 标题 2「宿舍报修」两个词都不在问题里，覆盖率 0
            IntentRoute r = service.route("补办校园卡怎么办");
            assertEquals(IntentType.NAVIGATION, r.getIntent());
            assertEquals("补办校园卡", r.getNavigation().getTitle());
            assertEquals(1.0, r.getScore());
        }

        @Test
        @DisplayName("全部未命中时走知识问答")
        void noHitAtAll() {
            // 问题切出的词与两个标题都没有交集，覆盖率 0
            IntentRoute r = service.route("国家奖学金申请条件是什么");
            assertEquals(IntentType.KNOWLEDGE, r.getIntent());
            assertEquals("未命中寒暄与导航规则", r.getReason());
        }
    }
}
