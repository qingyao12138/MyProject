package org.example.demo.util;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * 从 Spring Security 的 Authentication 里取当前用户身份。
 * <p>
 * 角色取 token 授权的单一角色（本系统一个账号一个角色），ADMIN 优先级最高。
 * <p>
 * 注意：这里必须返回真实角色名而不是"ADMIN / DEPT_ADMIN / 其他都算学生"的
 * 三态映射——早期版本正是这么写的，结果审核员（REVIEWER）到 Service 层
 * 身份被压成 STUDENT，审核请求被 requireDocumentPermission 拒成 400。
 * 新增角色时不需要改这里，只有角色优先级需要调整时才动。
 */
public final class AuthUtils {

    private AuthUtils() {
    }

    public static Long userId(Authentication authentication) {
        return authentication == null ? null : (Long) authentication.getPrincipal();
    }

    public static String roleOf(Authentication authentication) {
        if (authentication == null) {
            return "STUDENT";
        }
        String fallback = null;
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if ("ROLE_ADMIN".equals(name)) {
                return "ADMIN";
            }
            if (name.startsWith("ROLE_") && fallback == null) {
                fallback = name.substring(5);
            }
        }
        return fallback == null ? "STUDENT" : fallback;
    }
}
