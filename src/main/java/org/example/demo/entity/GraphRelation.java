package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识图谱关系边。
 *
 * <p>relation 取值：OFFERED_BY（导航→部门）/ TAUGHT_BY（课程→教师）/
 * HELD_IN（课程→教室）/ BELONGS_TO（文档→部门）。
 */
@Data
@TableName("graph_relation")
public class GraphRelation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sourceId;

    private Long targetId;

    private String relation;

    /** 关系属性（JSON 文本），如某门课的上课星期与节次 */
    private String props;

    private Double weight;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;
}
