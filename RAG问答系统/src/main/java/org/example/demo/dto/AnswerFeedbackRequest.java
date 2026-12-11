package org.example.demo.dto;

import lombok.Data;

/**
 * 提交一条答案评价。
 *
 * <p>只有 historyId 是必填的：问题文本、答案归属都由服务端回查 chat_history，
 * 不信任前端传的内容。否则谁都能伪造一条"某难题被踩了 100 次"，
 * 让缺口清单失去意义。
 */
@Data
public class AnswerFeedbackRequest {

    /** chat_history 主键，来自 SSE done 事件里的 id */
    private Long historyId;

    /** 1 = 好评，-1 = 差评 */
    private Integer rating;

    /** 差评原因，好评时忽略 */
    private String reason;

    /** 补充说明，超长会被截断 */
    private String comment;

    /** 提交时选的思考档位，用于分档满意度 */
    private String thinkLevel;

    /** 这条回答是否来自缓存命中 */
    private Boolean cached;
}
