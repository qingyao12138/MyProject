package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识图谱实体节点。
 *
 * <p>type 取值：DEPARTMENT / NAVIGATION / DOCUMENT / COURSE / TEACHER / ROOM。
 * norm_key 是匹配用的归一化名（小写、去空白标点），问句匹配时直接拿它做子串比对。
 */
@Data
@TableName("graph_entity")
public class GraphEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String type;

    private String name;

    private String normKey;

    private Long departmentId;

    /** 附加属性（JSON 文本），如课程的上课周次 */
    private String props;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;
}
