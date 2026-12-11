package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("users")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    private String studentNumber;

    private String email;

    private Integer status;

    /** 连续登录失败次数，成功登录后清零 */
    private Integer failedAttempts;

    /** 锁定截止时间，NULL 表示未锁定 */
    private LocalDateTime lockedUntil;

    /**
     * 令牌版本：JWT 里带 ver，过滤器每次请求与它比对。
     * 改密、重置密码、启用/禁用、主动登出都会 +1，从而让所有旧令牌立即失效。
     */
    private Integer tokenVersion;

    /**
     * 所属部门。仅 DEPT_ADMIN 角色使用（部门管理员归属哪个部门）；
     * 学生/超管为 NULL。关联 departments.id。
     */
    private Long departmentId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
