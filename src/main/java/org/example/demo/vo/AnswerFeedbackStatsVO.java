package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 反馈看板的汇总数据。
 *
 * <p>一次性返回，避免前端为了画一张看板发五六个请求——看板本来就是低频页面，
 * 多一次往返不划算，而且分开请求容易出现"总数和分项对不上"的尴尬。
 */
@Data
public class AnswerFeedbackStatsVO {

    private long total;
    private long good;
    private long bad;

    /** 满意度百分比，保留一位小数。total 为 0 时为 null，前端显示"—"而不是 0% */
    private Double satisfaction;

    private List<LevelStat> byThinkLevel;
    private List<ReasonStat> byReason;
    private List<TrendStat> trend;

    /** 分思考档位：开思考到底有没有提升好评率，看这张表 */
    @Data
    public static class LevelStat {
        private String level;
        private long total;
        private long good;
        private long bad;
        private Double satisfaction;
    }

    /** 差评原因分布：指向"该补文档"还是"该调 prompt" */
    @Data
    public static class ReasonStat {
        private String reason;
        private long total;
    }

    @Data
    public static class TrendStat {
        private String day;
        private long good;
        private long bad;
    }

    /** 知识库缺口：同一类问题被踩了多次，说明资料里真没有 */
    @Data
    public static class GapStat {
        private String question;
        private long total;
        private String reasons;
        private String comments;
        private LocalDateTime lastTime;

        /** 已转成的待解答单 id；null = 还没转，前端显示「转待办」按钮 */
        private Long pendingId;

        /** 待解答单状态：0=待解答，1=已解答（已补录知识库）；null = 未转 */
        private Integer pendingStatus;
    }
}
