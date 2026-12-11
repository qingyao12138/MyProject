package org.example.demo.dto;

import lombok.Data;

/** 超级管理员为部门创建管理员账号 */
@Data
public class CreateDepartmentAdminRequest {

    private String username;

    private String password;
}
