package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PendingQuestionVO {

    private Long id;

    private Long userId;

    /** 提问学生用户名 */
    private String studentName;

    private String sessionId;

    private Long historyId;

    private String question;

    /** 0=待解答 1=已解答 2=已关闭 */
    private Integer status;

    private String answer;

    private Long suggestedDepartmentId;

    private String suggestedDepartmentName;

    /** NULL = 公共池（任何部门可认领） */
    private Long chosenDepartmentId;

    private String chosenDepartmentName;

    private Long answeredBy;

    private String answeredByName;

    private LocalDateTime answeredAt;

    /** 回答入库生成的文档 id（非空表示已沉淀进知识库） */
    private Long documentId;

    private LocalDateTime createTime;
}
