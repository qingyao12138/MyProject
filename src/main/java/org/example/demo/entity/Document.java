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

    @TableLogic
    private Integer deleted;
}
