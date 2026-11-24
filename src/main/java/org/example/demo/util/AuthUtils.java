package org.example.demo.util;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * 从 Spring Security 的 Authentication 里取当前用户身份。
 * <p>
 * 角色取的是 token 里授予的单一角色（本系统一个账号一个角色）。ADMIN 优先级最高：
 * 守卫放在第一位能避免未来多角色账号因 authorities 顺序不同导致判定漂移。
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
        String deptAdmin = null;
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if ("ROLE_ADMIN".equals(name)) {
                return "ADMIN";
            }
            if ("ROLE_DEPT_ADMIN".equals(name)) {
                deptAdmin = "DEPT_ADMIN";
            }
        }
        return deptAdmin == null ? "STUDENT" : deptAdmin;
    }
}
