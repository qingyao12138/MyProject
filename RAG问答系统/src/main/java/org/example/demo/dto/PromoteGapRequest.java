package org.example.demo.dto;

import lombok.Data;

/**
 * 知识缺口转待办的请求。
 *
 * <p>question 用缺口清单里的原文；departmentId 为空表示进公共池，
 * 任何有答疑权限的部门管理员都可以认领。
 */
@Data
public class PromoteGapRequest {

    private String question;

    private Long departmentId;
}
