package org.example.demo;

import org.example.demo.util.CitationVerifier;
import org.example.demo.vo.CitationReport;
import org.example.demo.vo.SourceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 引用校验器白盒测试。
 * <p>
 * 直接实例化被测类，不启动 Spring 上下文——CitationVerifier 是纯规则类，
 * 依赖只有正则与字符串处理，单元测试即可完整覆盖其分支。
 * <p>
 * 重点覆盖四类分支：空值短路、无引用标注、悬空引用、原文缺数字；
 * 以及两条回归用例（引用标记里的数字不能被当成事实数字、步骤序号不算事实）。
 */
class CitationVerifierTest {

    private CitationVerifier verifier;

    @BeforeEach
    void setUp() {
        verifier = new CitationVerifier();
    }

    private SourceVO source(String content) {
        SourceVO vo = new SourceVO();
        vo.setContent(content);
        return vo;
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("空值与边界输入走短路")
    class NullAndBlank {

        @Test
        void 空答案直接判定有依据() {
            CitationReport r = verifier.verify("", List.of(source("任何内容")));
            assertTrue(r.getGrounded());
            assertEquals(1.0, r.getCoverage());
            assertEquals(0, r.getCheckedSentences());
        }

        @Test
        void null答案直接判定有依据() {
            CitationReport r = verifier.verify(null, List.of(source("任何内容")));
            assertTrue(r.getGrounded());
        }

        @Test
        void 无来源时直接判定有依据() {
            // 没检索到资料就走拒答文案，没有可校验的对象
            CitationReport r = verifier.verify("校园卡补办需要 20 元。", List.of());
            assertTrue(r.getGrounded());
            assertEquals(1.0, r.getCoverage());
        }

        @Test
        void 来源为null时直接判定有依据() {
            CitationReport r = verifier.verify("校园卡补办需要 20 元。", null);
            assertTrue(r.getGrounded());
        }

        @Test
        void 来源内容为null不抛异常() {
            CitationReport r = verifier.verify("校园卡补办需要 20 元 [1]。",
                    List.of(new SourceVO()));
            assertFalse(r.getGrounded());
            assertFalse(r.getUnsupported().isEmpty());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("正常引用路径")
    class Grounded {

        @Test
        void 数字在原文中能找到则通过() {
            List<SourceVO> sources = List.of(
                    source("校园卡补办需缴纳工本费 20 元，地点为学生服务中心一楼。"));
            CitationReport r = verifier.verify("补办校园卡需要缴纳 20 元 [1]。", sources);
            assertTrue(r.getGrounded());
            assertEquals(1, r.getCheckedSentences());
            assertEquals(1.0, r.getCoverage());
            assertTrue(r.getDanglingRefs().isEmpty());
            assertTrue(r.getUnsupported().isEmpty());
        }

        @Test
        void 多个引用编号的证据会合并() {
            // 逗号不是切句符，这一行整体算一句
            List<SourceVO> sources = List.of(
                    source("奖学金每年 8000 元。"),
                    source("申请条件为绩点 3.0 以上。"));
            CitationReport r = verifier.verify(
                    "奖学金金额为 8000 元 [1]，绩点要求 3.0 [2]。", sources);
            assertTrue(r.getGrounded());
            assertEquals(1, r.getCheckedSentences());
        }

        @Test
        void 多句各自统计时两句都通过() {
            List<SourceVO> sources = List.of(
                    source("奖学金每年 8000 元。申请条件为绩点 3.0 以上。"));
            CitationReport r = verifier.verify(
                    "奖学金金额为 8000 元 [1]。绩点要求是 3.0 [1]。", sources);
            assertEquals(2, r.getCheckedSentences());
            assertEquals(1.0, r.getCoverage());
            assertTrue(r.getGrounded());
        }

        @Test
        void 同一句多个引用只要任一来源含该数字即通过() {
            List<SourceVO> sources = List.of(
                    source("本页没有相关数字。"),
                    source("办理时限为 5 个工作日。"));
            CitationReport r = verifier.verify("办理时限是 5 个工作日 [1][2]。", sources);
            assertTrue(r.getGrounded());
        }

        @Test
        void 小数与时间格式的数字可以匹配() {
            List<SourceVO> sources = List.of(
                    source("图书馆开放时间为 8:00 至 22:00，逾期费每天 0.1 元。"));
            CitationReport r = verifier.verify(
                    "图书馆 8:00 开放 [1]，逾期费为 0.1 元每天 [1]。", sources);
            assertTrue(r.getGrounded());
            assertEquals(1, r.getCheckedSentences());
        }

        @Test
        void 不含数字的句子不参与校验() {
            List<SourceVO> sources = List.of(source("补办流程见下文。"));
            CitationReport r = verifier.verify(
                    "校园卡遗失后请先挂失。\n然后到学生服务中心办理。", sources);
            assertTrue(r.getGrounded());
            assertEquals(0, r.getCheckedSentences());
            assertEquals(1.0, r.getCoverage());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("未标注引用")
    class Unsupported {

        @Test
        void 含数字但没有任何引用标记判为无依据() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify("补办校园卡需要缴纳 20 元。", sources);
            assertFalse(r.getGrounded());
            assertEquals(1, r.getCheckedSentences());
            assertEquals(1, r.getUnsupported().size());
            assertTrue(r.getUnsupported().get(0).contains("未标注引用"));
            assertEquals(0.0, r.getCoverage());
        }

        @Test
        void 覆盖率按通过句数与受检句数计算() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify(
                    "补办校园卡需要缴纳 20 元 [1]。\n另外还需缴纳挂失费 15 元。", sources);
            assertEquals(2, r.getCheckedSentences());
            assertEquals(0.5, r.getCoverage());
            assertFalse(r.getGrounded());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("悬空引用")
    class Dangling {

        @Test
        void 引用编号超过来源数量判为悬空() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify("补办校园卡需要缴纳 20 元 [3]。", sources);
            assertFalse(r.getGrounded());
            // 悬空编号既进 danglingRefs，也在 unsupported 里标注"引用编号不存在"
            assertEquals(List.of(3), r.getDanglingRefs());
            assertEquals(1, r.getUnsupported().size());
            assertTrue(r.getUnsupported().get(0).contains("引用编号不存在"));
        }

        @Test
        void 编号0判为悬空() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify("补办校园卡需要缴纳 20 元 [0]。", sources);
            assertEquals(List.of(0), r.getDanglingRefs());
        }

        @Test
        void 悬空编号去重后按出现顺序收集() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify(
                    "补办需要 20 元 [7]。\n另外挂失费 15 元 [7]。", sources);
            assertEquals(List.of(7), r.getDanglingRefs());
        }

        @Test
        void 悬空引用同样计入覆盖率分母() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify("补办校园卡需要缴纳 20 元 [3]。", sources);
            assertEquals(1, r.getCheckedSentences());
            assertEquals(0.0, r.getCoverage());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("回归用例：历史上的误判")
    class Regression {

        @Test
        void 引用标记内的数字不得当作事实数字() {
            // 曾经的缺陷：先把 [1] 当普通文本，里面的 1 被当成事实数字去原文里找，
            // 导致每句话都判"原文无 1"
            List<SourceVO> sources = List.of(source("校园卡补办流程说明。"));
            CitationReport r = verifier.verify("校园卡遗失后应先挂失 [1]，再申请补办 [2]。", sources);
            // 两个句子本身不含事实数字（1 和 2 是引用编号），应当直接通过
            assertEquals(0, r.getCheckedSentences());
            assertTrue(r.getGrounded());
        }

        @Test
        void 行首步骤序号不算事实数字() {
            List<SourceVO> sources = List.of(source("办理步骤：到学生服务中心申请。"));
            CitationReport r = verifier.verify("1. 到学生服务中心申请\n2. 缴纳工本费", sources);
            // "1." "2、" 是列表序号，句子里没有其他事实数字
            assertEquals(0, r.getCheckedSentences());
            assertTrue(r.getGrounded());
        }

        @Test
        void 少于四个字的句子被跳过() {
            List<SourceVO> sources = List.of(source("说明。"));
            // "20元" 与 "3.0" 都只有 3 个字，低于切句的最小长度
            CitationReport r = verifier.verify("20元\n3.0", sources);
            assertEquals(0, r.getCheckedSentences());
            assertTrue(r.getGrounded());
        }

        @Test
        void 换行与空行不影响切句() {
            List<SourceVO> sources = List.of(source("补办需要 20 元。"));
            CitationReport r = verifier.verify("\n\n补办校园卡需要缴纳 20 元 [1]。\n\n", sources);
            assertEquals(1, r.getCheckedSentences());
            assertTrue(r.getGrounded());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("截断长度")
    class Snippet {

        @Test
        void 超长句子的摘要会被截断到42字以内() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 30; i++) {
                sb.append("一二三四五六七八九十");
            }
            sb.append("还需 99 元");
            List<SourceVO> sources = List.of(source("无此金额。"));
            CitationReport r = verifier.verify(sb.toString(), sources);
            assertFalse(r.getUnsupported().isEmpty());
            String entry = r.getUnsupported().get(0);
            // 42 字正文 + 括注
            assertTrue(entry.length() <= 60, "摘要过长: " + entry.length());
        }
    }
}
