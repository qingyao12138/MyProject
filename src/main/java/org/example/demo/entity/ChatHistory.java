package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chat_history")
public class ChatHistory {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /**
     * 会话标识：同一轮多轮对话共用一个值
     */
    private String sessionId;

    private String question;

    private String answer;

    private String sources;

    /**
     * 会话的自定义标题，同一 sessionId 的各轮冗余存一份。
     * <p>
     * 为空表示用户没改过名，前端回落显示当轮问题。之所以不做独立会话表：
     * 这里唯一的需求是「改个名字」，建表要连带迁移历史、维护生命周期，
     * 而一列就够了——代价只是每个会话多存几份重复标题。
     */
    private String sessionTitle;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
