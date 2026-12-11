package org.example.demo.vo;

import lombok.Data;

@Data
public class DepartmentVO {

    private Long id;

    private String name;

    private String contact;

    /**
     * 机构分类码（PARTY / ADMIN / TEACHING / SUPPORT / AFFILIATED / ENTERPRISE）。
     * 前端按它给下拉分组；分组标题用 {@link #categoryLabel}。
     */
    private String category;

    /** 分类的中文名（「教学机构」等），由后端按枚举填好，前端不必再维护映射表 */
    private String categoryLabel;

    /** 本部门文档数（未删除） */
    private Long documentCount;

    /** 待解答数（本部门直派 + 公共池中建议本部门的） */
    private Long pendingCount;

    /** 部门管理员账号名（展示第一个，可能为空=尚未创建） */
    private String adminName;

    /** 部门管理员账号数量（支持一部门多账号，展示「等 N 个」） */
    private Long adminCount;
}
