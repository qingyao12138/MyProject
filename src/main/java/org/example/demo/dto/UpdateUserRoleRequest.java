package org.example.demo.dto;

import lombok.Data;

/** 修改账号的角色与部门（超管操作） */
@Data
public class UpdateUserRoleRequest {

    /** 目标角色名，必须是 roles 表里存在的角色 */
    private String role;

    /**
     * 归属部门。
     * <p>
     * DEPT_ADMIN 必填（数据范围要靠它判定）；其他角色可以留空，
     * 也可以挂一个部门用于统计归属。
     */
    private Long departmentId;
}
