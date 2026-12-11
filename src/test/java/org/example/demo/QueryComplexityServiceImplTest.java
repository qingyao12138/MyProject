package org.example.demo;

import org.example.demo.config.RagProperties;
import org.example.demo.enums.QueryComplexity;
import org.example.demo.service.impl.QueryComplexityServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 自适应检索的复杂度分级。
 *
 * <p>只测规则边界，不启动 Spring：分级是纯函数，出错只会影响成本，不会影响答案，
 * 但边界一旦判错，LOW 会把复杂问题也送进轻链路，所以关键样本要钉住。
 */
class QueryComplexityServiceImplTest {

    private final RagProperties properties = new RagProperties();
    private final QueryComplexityServiceImpl service = new QueryComplexityServiceImpl(properties);

    @Test
    @DisplayName("单点事实短句判 LOW")
    void shortFactIsLow() {
        assertEquals(QueryComplexity.LOW, service.classify("图书馆几点开门"));
        assertEquals(QueryComplexity.LOW, service.classify("学校有几个校区"));
        assertEquals(QueryComplexity.LOW, service.classify("补办校园卡需要带什么材料"));
    }

    @Test
    @DisplayName("多诉求/比较/长问句判 HIGH")
    void compoundIsHigh() {
        // 两个疑问词 + 逗号分句
        assertEquals(QueryComplexity.HIGH, service.classify("转专业要什么条件，学费怎么算"));
        // 比较标记
        assertEquals(QueryComplexity.HIGH, service.classify("计算机学院和数学学院有什么区别"));
        // 并列词
        assertEquals(QueryComplexity.HIGH, service.classify("补办学生证以及校园卡分别要带什么"));
        // 长度达到阈值
        assertEquals(QueryComplexity.HIGH,
                service.classify("国家奖学金和国家励志奖学金的申请条件与材料清单分别是哪些"));
    }

    @Test
    @DisplayName("超过简单阈值但未到复杂阈值判 MEDIUM")
    void mediumWhenNotShortEnough() {
        assertEquals(QueryComplexity.MEDIUM,
                service.classify("校外人员进入图书馆需要办理什么手续"));
    }

    @Test
    @DisplayName("开关关闭时一律 MEDIUM")
    void disabledFallsBackToMedium() {
        properties.getAdaptive().setEnabled(false);
        assertEquals(QueryComplexity.MEDIUM, service.classify("图书馆几点开门"));
        assertEquals(QueryComplexity.MEDIUM, service.classify("转专业要什么条件，学费怎么算"));
    }
}
