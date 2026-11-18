package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户长期记忆。
 * <p>
 * 与 {@link ChatHistory} 的分工：ChatHistory 记「这次对话说了什么」，只在一个 sessionId 内有效；
 * UserMemory 记「这个人是谁、关心什么」，跨会话长期有效，每轮问答都会取 topN 注入 prompt。
 */
@Data
@TableName("user_memory")
public class UserMemory {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /**
     * profile：身份（学院/年级/专业）；preference：偏好；goal：目标；fact：其他事实
     */
    private String kind;

    private String content;

    /**
     * 产生该记忆的原始问题，便于回溯
     */
    private String sourceQuestion;

    /**
     * 被注入 prompt 的次数
     */
    private Integer hitCount;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
