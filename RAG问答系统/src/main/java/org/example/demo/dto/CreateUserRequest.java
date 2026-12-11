package org.example.demo.dto;

import lombok.Data;

/**
 * 超管创建账号（用户管理页）。
 * <p>
 * 角色白名单：STUDENT/TEACHER/REVIEWER/DEPT_ADMIN/AUDITOR/ADMIN。
 * departmentId 只在 DEPT_ADMIN 时必填，其余角色忽略。
 */
@Data
public class CreateUserRequest {

    private String username;

    private String password;

    private String role;

    private Long departmentId;
}
