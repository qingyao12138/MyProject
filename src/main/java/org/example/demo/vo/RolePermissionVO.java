package org.example.demo.vo;

import lombok.Data;

import java.util.List;

@Data
public class RolePermissionVO {

    private String role;

    /** 角色中文名（学生/教师/…） */
    private String roleLabel;

    private List<String> permissions;

    /**
     * 是否允许在页面上编辑。超级管理员恒为 false：
     * 代码层对 ADMIN 有「全权限」兜底，页面上改它的勾选不会真正生效，
     * 与其给出会误导的交互，不如明确标注不可编辑。
     */
    private Boolean editable;
}
