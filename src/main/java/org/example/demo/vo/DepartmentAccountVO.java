package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 部门下的账号，或可绑定到部门的候选账号。
 * <p>
 * 部门管理页用它回答两个问题：「这个部门现在有哪些账号」
 * 和「还有谁可以加进来」。候选列表里的 departmentName 是账号当前所属部门，
 * 非空表示绑定操作会把这个人从原部门转过来。
 */
@Data
public class DepartmentAccountVO {

    private Long id;

    private String username;

    private String roleName;

    private String roleLabel;

    /** 1 启用 / 0 禁用（禁用的账号保留部门归属，便于恢复） */
    private Integer status;

    private LocalDateTime createTime;

    private Long departmentId;

    private String departmentName;
}
