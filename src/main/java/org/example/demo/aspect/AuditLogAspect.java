package org.example.demo.aspect;

import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.LoginRequest;
import org.example.demo.dto.RegisterRequest;
import org.example.demo.entity.OperationLog;
import org.example.demo.entity.User;
import org.example.demo.mapper.OperationLogMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.util.AuditDetailContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 审计日志切面：拦截 {@link AuditLog} 标注的方法，把「谁 / 从哪 / 做了什么 / 成没成」落库。
 * <p>
 * 三条硬性约束：
 * <ul>
 *   <li><b>绝不影响业务</b>：写日志失败只记应用日志，不改变接口结果，也不吞业务异常。</li>
 *   <li><b>密码绝不落库</b>：参数序列化后统一把 password 值替换为 ***，登录/注册都走这条。</li>
 *   <li><b>文件只记元信息</b>：MultipartFile 记录文件名和大小，不序列化内容。</li>
 * </ul>
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    /**
     * 参数 JSON 里任何以 password 结尾的键（password / oldPassword / newPassword），
     * 值统一替换成 ***。
     * <p>
     * 只匹配精确的 "password" 会漏掉改密接口的 oldPassword/newPassword——
     * 那意味着用户的新旧密码原样写进审计表，是比不记日志更严重的问题。
     */
    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("(?i)\"([a-z]*password)\"\\s*:\\s*\"[^\"]*\"");

    private static final int MAX_DETAIL = 500;
    private static final int MAX_ERROR = 480;

    private final OperationLogMapper operationLogMapper;
    private final UserMapper userMapper;
    private final ObjectMapper objectMapper;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint pjp, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            Object result = pjp.proceed();
            // 业务方法可能不抛异常、而是返回 Result.error（例如改密码的 400）。
            // 只看「有没有抛异常」会把"密码不对"记成一次成功改密，所以按返回值再判一次
            boolean ok = !(result instanceof Result<?> r) || r.getCode() == 200;
            String error = ok ? null : ((Result<?>) result).getMessage();
            record(auditLog, pjp.getArgs(), ok, error, System.currentTimeMillis() - start);
            return result;
        } catch (Throwable e) {
            // 先记失败再原样抛出：这里只观察，不改变异常语义
            record(auditLog, pjp.getArgs(), false, e.getMessage(), System.currentTimeMillis() - start);
            throw e;
        } finally {
            // ThreadLocal 必须清：线程池复用线程，不清会把这次请求的 diff
            // 带到下一个请求的审计记录里
            AuditDetailContext.clear();
        }
    }

    private void record(AuditLog auditLog, Object[] args, boolean success, String error, long costMs) {
        try {
            OperationLog entry = new OperationLog();
            entry.setModule(auditLog.module());
            entry.setOperation(auditLog.action());
            entry.setResult(success ? 1 : 0);
            entry.setErrorMsg(truncate(error, MAX_ERROR));
            entry.setCostMs((int) Math.min(costMs, Integer.MAX_VALUE));
            entry.setCreateTime(LocalDateTime.now());
            entry.setIp(currentIp());

            String username = extractUsername(args);
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            // 登录接口执行时还没有认证信息，principal 是字符串 anonymousUser，instanceof 会挡住
            if (auth != null && auth.getPrincipal() instanceof Long userId) {
                entry.setUserId(userId);
                // 改密码、上传这类接口的入参里没有用户名，只能按 userId 兜一次。
                // 这些接口本身低频，一次主键查询换来日志可读，值得
                if (username == null) {
                    username = lookupUsername(userId);
                }
            }
            entry.setUsername(username);

            String precise = AuditDetailContext.get();
            if (StringUtils.hasText(precise)) {
                // 业务侧算好的变更摘要优先：权限矩阵这类接口的参数是 id/集合，
                // 直接序列化只能看出"提交过"，看不出"改了什么"
                entry.setDetail(truncate(precise, MAX_DETAIL));
            } else if (auditLog.recordArgs()) {
                entry.setDetail(describeArgs(args));
            }

            operationLogMapper.insert(entry);
        } catch (Exception e) {
            // 审计是旁路能力，任何故障都不能让用户的操作失败
            log.warn("审计日志写入失败（不影响业务）：{}", e.getMessage());
        }
    }

    /**
     * 把参数压成可读摘要。过滤掉 Servlet 对象（序列化会炸）、
     * 文件只留文件名和大小（内容可能几十 MB）。
     */
    private String describeArgs(Object[] args) {
        List<Object> kept = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null || arg instanceof HttpServletRequest || arg instanceof HttpServletResponse) {
                continue;
            }
            if (arg instanceof MultipartFile file) {
                kept.add("file=" + file.getOriginalFilename() + " (" + file.getSize() + "B)");
                continue;
            }
            if (arg instanceof Authentication) {
                continue;
            }
            kept.add(arg);
        }
        if (kept.isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(kept);
            // 保留原键名（oldPassword/newPassword），只把值换成 ***，
            // 这样日志仍能看出「改的是哪个字段」，但拿不到密码
            Matcher matcher = PASSWORD_PATTERN.matcher(json);
            StringBuilder masked = new StringBuilder();
            while (matcher.find()) {
                matcher.appendReplacement(masked, "\"" + matcher.group(1) + "\":\"***\"");
            }
            matcher.appendTail(masked);
            return truncate(masked.toString(), MAX_DETAIL);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 登录/注册执行时 SecurityContext 还没有身份，用户名只能从入参拿。
     * 拿到用户名，日志里才能回答「是谁在反复试密码」。
     */
    private String extractUsername(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof LoginRequest req) {
                return req.getUsername();
            }
            if (arg instanceof RegisterRequest req) {
                return req.getUsername();
            }
            if (arg instanceof Map<?, ?> map && map.get("username") instanceof String name) {
                return name;
            }
        }
        return null;
    }

    /** 按 userId 反查用户名。查不到或出错都返回 null——审计不能因为这一下失败而不写整条记录 */
    private String lookupUsername(Long userId) {
        try {
            User user = userMapper.selectById(userId);
            return user == null ? null : user.getUsername();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 取真实来源 IP。
     * <p>
     * 与 {@link org.example.demo.config.ApiRateLimitFilter#clientIp} 同一套规则：
     * 只有 remoteAddr 是内网地址（nginx 容器 / Docker 网关）时才信任 X-Forwarded-For。
     * 审计日志里如果无条件信任这个头，客户端可以随手写一个假 IP——
     * 「操作可追溯」就退化成「操作可伪造」。
     */
    private String currentIp() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return null;
        }
        HttpServletRequest request = attrs.getRequest();
        String remote = request.getRemoteAddr();
        if (isPrivateAddress(remote)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (StringUtils.hasText(forwarded)) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remote;
    }

    /**
     * 内网地址判定，与 ApiRateLimitFilter 保持一致。
     * 172 段必须按第二段精确判：172.2.x.x 是公网地址，startsWith 糊过去等于允许伪造。
     */
    private boolean isPrivateAddress(String address) {
        if (address == null) {
            return false;
        }
        if (address.startsWith("127.") || address.startsWith("10.")
                || address.startsWith("192.168.")
                || "0:0:0:0:0:0:0:1".equals(address) || "::1".equals(address)) {
            return true;
        }
        if (address.startsWith("172.")) {
            String[] parts = address.split("\\.");
            if (parts.length > 1) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}
