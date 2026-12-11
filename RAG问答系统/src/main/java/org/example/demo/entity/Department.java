package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 部门（学校/学院的下属单位）。
 * <p>
 * 一个部门对应一个 DEPT_ADMIN 账号（由超级管理员在部门管理页创建）：
 * 该账号负责本部门的文档上传，以及解答学生提交给本部门的待解答问题。
 */
@Data
@TableName("departments")
public class Department {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** 对外联系方式（电话/办公地点），展示在部门下拉与解答页，便于学生追问 */
    private String contact;

    /**
     * 机构分类：PARTY / ADMIN / TEACHING / SUPPORT / AFFILIATED / ENTERPRISE。
     * 对应官网「机构设置」的栏目，用于下拉分组与部门管理页筛选。
     *
     * @see org.example.demo.enums.DepartmentCategory
     */
    private String category;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
