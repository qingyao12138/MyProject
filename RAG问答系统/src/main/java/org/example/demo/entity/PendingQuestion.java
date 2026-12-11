package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 待解答问题（拒答问题的流转单）。
 * <p>
 * 生命周期：学生提问被拒答 → 可选择提交给某部门（或交给公共池）→
 * 部门管理员回答 → 回答切块向量化入知识库（document_id 溯源）→ status=1。
 * 无效/重复问题由管理员关闭（status=2）。
 */
@Data
@TableName("pending_questions")
public class PendingQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 提问学生 */
    private Long userId;

    private String sessionId;

    /** 关联那一轮拒答的 chat_history 记录（前端从 ChatVO.id 拿到） */
    private Long historyId;

    private String question;

    /**
     * 系统建议部门：拒答时从低置信候选分块的文档部门里取频次最高者。
     * 只是提示线索，管理员列表里以「疑似 XX 部门」展示。
     */
    private Long suggestedDepartmentId;

    /** 学生自选部门；NULL = 公共池（任何部门可认领，认领时回填为本部门） */
    private Long chosenDepartmentId;

    /** 0=待解答 1=已解答 2=已关闭 */
    private Integer status;

    private String answer;

    private Long answeredBy;

    private LocalDateTime answeredAt;

    /** 回答入库后生成的 documents.id，便于溯源「这条知识来自哪次答疑」 */
    private Long documentId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
