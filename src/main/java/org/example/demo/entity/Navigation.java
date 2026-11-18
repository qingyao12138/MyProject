package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("navigation")
public class Navigation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String steps;

    private String materials;

    private String department;

    private String contact;

    private String source;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
