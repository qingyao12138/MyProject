package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 单条回答的评价（赞 / 踩）。
 *
 * <p>和 {@link Feedback} 的区别：那个是用户主动提意见的工单，这个是每条回答下的埋点。
 * 工单低频、需要人工处理；埋点高频、直接进统计。
 */
@Data
@TableName("answer_feedback")
public class AnswerFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 对应 chat_history 的主键。前端从 SSE 的 done 事件里拿到这个 id，
     * 所以只有"已经落库"的回答才能被评价——正在流的、失败的都不算。
     */
    private Long historyId;

    private Long userId;

    /** 1 = 好评，-1 = 差评。库里有 check 约束，别传 0 */
    private Integer rating;

    /** 差评原因，好评时为空 */
    private String reason;

    private String comment;

    /** 问题快照：缺口清单按这一列聚合，不必回表读大文本 */
    private String question;

    /** 提交时的思考档位（off/low/medium/high），用于分档看满意度 */
    private String thinkLevel;

    /** 该回答是否来自缓存命中 */
    private Boolean cached;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
