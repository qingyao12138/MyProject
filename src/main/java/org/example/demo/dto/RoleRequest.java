package org.example.demo.dto;

import lombok.Data;

/** 新建 / 修改角色（权限配置页「角色管理」） */
@Data
public class RoleRequest {

    /** 角色名：大写字母/数字/下划线，创建后不可修改 */
    private String name;

    /** 中文名 */
    private String label;

    private String description;

    /** 可选：从某个已有角色复制权限 */
    private String copyFrom;
}
