package org.example.demo.vo;

import lombok.Data;
import org.example.demo.enums.IntentType;

/**
 * 意图识别结果。
 * <p>
 * 带上命中理由与得分，便于在日志里回看"为什么这题被判成了导航意图"，
 * 也方便论文里说明规则的可解释性。
 */
@Data
public class IntentRoute {

    private IntentType intent;

    /**
     * 命中的导航条目，仅 NAVIGATION 意图有值
     */
    private NavigationVO navigation;

    /**
     * 导航匹配得分：命中标题词数 / 标题词总数
     */
    private Double score;

    /**
     * 判定依据，写入日志
     */
    private String reason;

    /**
     * 寒暄类意图的直接回复文案，不需要经过大模型
     */
    private String reply;

    public static IntentRoute of(IntentType intent, String reason) {
        IntentRoute route = new IntentRoute();
        route.setIntent(intent);
        route.setReason(reason);
        return route;
    }

    public static IntentRoute chitchat(String reason, String reply) {
        IntentRoute route = of(IntentType.CHITCHAT, reason);
        route.setReply(reply);
        return route;
    }

    public static IntentRoute navigation(NavigationVO navigation, double score, String reason) {
        IntentRoute route = of(IntentType.NAVIGATION, reason);
        route.setNavigation(navigation);
        route.setScore(score);
        return route;
    }
}
