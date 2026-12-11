package org.example.demo.dto;

import lombok.Data;

/**
 * 学生提交待解答问题的请求。
 * <p>
 * suggestedDepartmentId 由前端从拒答响应的 ChatVO 里带回（后端在拒答时已算出），
 * 仅作管理员的线索提示，可信度无关紧要；chosenDepartmentId 为空 =
 * 学生选择「交给学校统一处理」→ 进公共池。
 */
@Data
public class SubmitQuestionRequest {

    private String question;

    private String sessionId;

    private Long historyId;

    private Long suggestedDepartmentId;

    private Long chosenDepartmentId;
}
