package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("documents")
public class Document {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String filename;

    private String source;

    private Integer status;

    private Long uploaderId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 发文时间。从正文里抽出来的明确日期（`发布…2024-05-20`），抽不到就是 null。
     * <p>
     * 和 createTime 的区别：createTime 是入库时间，批量导入时全是一个时刻，
     * 用它判断新旧会把所有资料看成同一天发布的。
     */
    private LocalDate publishedAt;

    /**
     * 失效时间。只认「有效期至 / 截止日期」这类明确说法，抽不到就是 null
     */
    private LocalDate expiresAt;

    /**
     * 官网原文链接。批量导入官网爬取的文档时从 docs.jsonl 回填；
     * 人工上传的附件（pdf/xlsx 等）没有对应网页，为空。
     * 前端据此在依据标签旁展示「查看原文」入口，文件名里的文章 ID 只是内部溯源用。
     */
    private String sourceUrl;

    /**
     * 归属部门。部门管理员上传时自动打标（取上传者的 department_id）；
     * 超管/学生上传与历史爬取文档为 NULL。
     * <p>
     * 语义：仅"知识归属 + 上传权限边界"，不控制检索可见性——知识库对全校共享，
     * 学生搜索不受部门限制。待解答问题的"suggested_department"线索也来自这里。
     */
    private Long departmentId;

    /** 文件内容 SHA-256（去重用）：同内容重复上传会被拒绝并告知已有文档 */
    private String contentHash;

    @TableLogic
    private Integer deleted;
}
