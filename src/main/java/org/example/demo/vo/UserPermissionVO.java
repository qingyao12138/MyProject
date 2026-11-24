package org.example.demo.vo;

import lombok.Data;

import java.util.List;

/**
 * 账号权限详情：区分「角色继承」「额外授予」「已收回」三部分，
 * 前端据此渲染勾选状态（勾上=有，取消=收回，灰色=角色继承不可单独取消？——
 * 实际可以取消，取消即写入 revoked）。
 */
@Data
public class UserPermissionVO {

    private Long userId;

    private String username;

    private String role;

    private String roleLabel;

    private String departmentName;

    /** 角色本身带来的权限 */
    private List<String> rolePermissions;

    /** 额外授予 */
    private List<String> granted;

    /** 从角色继承中收回 */
    private List<String> revoked;

    /** 最终生效（后端算好，前端直接展示，避免两边算法不一致） */
    private List<String> effective;

    /** 超级管理员不可配置（恒有全部权限） */
    private Boolean editable;
}
