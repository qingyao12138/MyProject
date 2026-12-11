package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DocumentVO {

    private Long id;
    private String filename;
    private String source;
    private Integer status;
    private String uploaderName;
    private LocalDateTime createTime;

    /**
     * 发文时间。从正文里抽出的明确日期，抽不到为 null。
     * 前端展示"资料新旧"要看这个，不能看 createTime——批量导入时入库时间是同一个时刻。
     */
    private java.time.LocalDate publishedAt;

    private String statusText;

    /**
     * 文档归属部门。null 表示历史爬取语料或超管上传的全局资料。
     * 前端据此显示「归属」标签，部门管理员一眼能看出哪些是自己的。
     */
    private Long departmentId;

    private String departmentName;

    /**
     * 数据范围是否允许当前账号操作这篇文档（审核/删除）。
     * 由后端按与 requireDocumentPermission 完全相同的部门规则算好；
     * 不含权限点判断——前端还要叠加 knowledge:review / knowledge:delete。
     * 两者都满足才显示按钮，避免"点了才被 400 拒绝"。
     */
    private Boolean editable;

    public void setStatus(Integer status) {
        this.status = status;
        switch (status) {
            case 0 -> this.statusText = "待审核";
            case 1 -> this.statusText = "已发布";
            case 2 -> this.statusText = "已下架";
            default -> this.statusText = "未知";
        }
    }
}