package org.example.demo.vo;

import lombok.Data;

/** 角色目录行：权限配置页「角色管理」用 */
@Data
public class RoleVO {

    private String name;

    private String label;

    private Integer builtin;

    private String description;

    /** 该角色下有多少账号 */
    private Integer userCount;

    /** 该角色拥有多少权限点 */
    private Integer permissionCount;
}
