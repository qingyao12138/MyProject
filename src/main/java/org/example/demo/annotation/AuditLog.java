package org.example.demo.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要写入操作审计日志的方法。
 * <p>
 * 只加在 Controller 的写操作上（登录、上传、审核、删除、改密等）。查询接口不记：
 * 日志表的价值在于「谁改了东西」，把每次 GET 都记进来只会淹没真正的关键操作。
 *
 * <pre>{@code
 * @AuditLog(module = "KNOWLEDGE", action = "上传文档")
 * @PostMapping("/upload")
 * public Result<Void> upload(...) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /** 模块：AUTH / KNOWLEDGE / CHAT / USER */
    String module();

    /** 动作描述，如：登录、上传文档、审核发布 */
    String action();

    /**
     * 是否记录方法参数摘要。默认记录；密码类参数由切面统一脱敏，
     * 文件参数只记文件名和大小。
     */
    boolean recordArgs() default true;
}
