package org.example.demo.dto;

import lombok.Data;

/**
 * 创建/更新部门
 */
@Data
public class DepartmentRequest {

    private String name;

    private String contact;

    /**
     * 机构分类码（PARTY/ADMIN/TEACHING/SUPPORT/AFFILIATED/ENTERPRISE）。
     * 管理页的分组下拉用；为空时后端按「行政机构」兜底，避免历史调用方传空直接失败。
     */
    private String category;
}
