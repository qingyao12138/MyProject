package org.example.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.example.demo.service.PermissionService;
import org.example.demo.util.JwtUtil;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final PermissionService permissionService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = getTokenFromRequest(request);

        if (StringUtils.hasText(token) && jwtUtil.validateToken(token)) {
            Long userId = jwtUtil.getUserIdFromToken(token);
            String username = jwtUtil.getUsernameFromToken(token);
            String role = jwtUtil.getRoleFromToken(token);

            // 每次请求从库里取有效权限（角色继承 + 账号授予 − 账号收回），
            // 因此权限配置页保存后立即生效，不需要用户重新登录、也不需要重启。
            // 为什么不复用 JWT 里的快照：token 有效期 24 小时，权限变更若等过期
            // 才生效，撤销权限就形同虚设（与"禁用账号后旧 token 仍可用"同类问题）。
            Set<String> permissions = permissionService.effectivePermissions(userId, role);

            List<GrantedAuthority> authorities = new ArrayList<>(permissions.size() + 1);
            // 保留 ROLE_ 前缀：Service 层的数据范围判定仍按角色（部门归属等语义与权限点无关）
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
            for (String code : permissions) {
                authorities.add(new SimpleGrantedAuthority("PERM:" + code));
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userId, null, authorities);

            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    private String getTokenFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
