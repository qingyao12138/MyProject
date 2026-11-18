package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作审计日志。由 {@link org.example.demo.aspect.AuditLogAspect} 在标注了
 * {@link org.example.demo.annotation.AuditLog} 的方法执行后写入，业务代码不直接操作。
 */
@Data
@TableName("operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人 ID。登录接口在执行时尚无认证信息，此字段为空 */
    private Long userId;

    /** 操作人用户名。冗余存储，用户删除后仍可追溯 */
    private String username;

    /** 模块：AUTH / KNOWLEDGE / CHAT / USER */
    private String module;

    /** 动作，如：登录、上传文档、审核发布 */
    private String operation;

    /** 操作对象摘要（参数 JSON，密码已脱敏） */
    private String detail;

    /** 来源 IP */
    private String ip;

    /** 1 成功，0 失败 */
    private Integer result;

    /** 失败原因，成功时为空 */
    private String errorMsg;

    /** 接口耗时（毫秒） */
    private Integer costMs;

    private LocalDateTime createTime;
}
