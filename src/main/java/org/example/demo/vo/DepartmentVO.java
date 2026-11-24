package org.example.demo.vo;

import lombok.Data;

@Data
public class DepartmentVO {

    private Long id;

    private String name;

    private String contact;

    /** 本部门文档数（未删除） */
    private Long documentCount;

    /** 待解答数（本部门直派 + 公共池中建议本部门的） */
    private Long pendingCount;

    /** 部门管理员账号名（展示第一个，可能为空=尚未创建） */
    private String adminName;

    /** 部门管理员账号数量（支持一部门多账号，展示「等 N 个」） */
    private Long adminCount;
}
