package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 角色。name 是代码里引用的稳定标识（STUDENT/TEACHER/... 或自定义角色名），
 * label 是可以改的中文名，builtin=1 表示内置角色（不可删除、不可改名）。
 */
@Data
@TableName("roles")
public class Role {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** 中文名，权限配置页展示用 */
    private String label;

    /** 1 = 内置角色：不可删除、不可改名，「恢复默认」只对它们生效 */
    private Integer builtin;

    private String description;

    private LocalDateTime createTime;
}
