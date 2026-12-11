package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 高频问答聚合出的办事导航卡片候选。
 * <p>
 * 学生在问答里反复问同一件事时，系统把同一簇的相似问题聚成一张卡片，
 * 先落到这张表里等管理员审核；通过后才写入 {@link Navigation} 正式上架。
 * 不直接写 navigation 的原因：自动生成的内容没有经过人工确认，
 * 步骤或部门写错会误导学生，而导航页是“照着办”的地方，错一条比没有更糟。
 */
@Data
@TableName("nav_candidate")
public class NavCandidate {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 问题簇标识：归一化问题的 MD5，唯一，防重复生成 */
    private String clusterKey;

    private String title;

    private String steps;

    private String materials;

    private String department;

    private String contact;

    /** 簇内原始问题，换行分隔，供审核人核对学生对同一件事的几种问法 */
    private String sampleQuestions;

    /** 簇内问答总次数 */
    private Integer askCount;

    /** 簇内涉及的会话数（去重）：一个人追问十次不应该算十次需求 */
    private Integer sessionCount;

    /** 0 待审核 / 1 已通过（已上架） / 2 已驳回 */
    private Integer status;

    /** 通过后生成的 navigation.id */
    private Long navId;

    private Long reviewerId;

    private LocalDateTime reviewTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
