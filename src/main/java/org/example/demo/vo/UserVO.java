package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserVO {

    private Long id;
    private String username;
    private String studentNumber;
    private String email;
    private Integer status;
    private LocalDateTime createTime;

    /** 角色名（ADMIN/DEPT_ADMIN/REVIEWER/TEACHER/AUDITOR/STUDENT），用户管理页展示与筛选用 */
    private String roleName;

    /** 归属部门（仅部门管理员有值），用户管理页联表带出 */
    private Long departmentId;
    private String departmentName;

    /** 有效权限码（角色继承 + 账号授予 − 账号收回），前端菜单与按钮据此渲染 */
    private java.util.List<String> permissions;
}