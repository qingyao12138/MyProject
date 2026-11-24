package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 权限点（系统内置的能力原子）。
 * <p>
 * code 是代码与前端共同引用的唯一标识（如 {@code knowledge:review}），
 * 一旦发布不要改名——改名等于把所有已授权账号的这项能力静默收回。
 */
@Data
@TableName("permissions")
public class Permission {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 权限码，格式 模块:动作 */
    private String code;

    /** 中文名，用于权限配置页展示 */
    private String name;

    /** 所属模块：chat / knowledge / pending / ops / admin */
    private String module;

    private String description;

    private Integer sort;

    private LocalDateTime createTime;
}
