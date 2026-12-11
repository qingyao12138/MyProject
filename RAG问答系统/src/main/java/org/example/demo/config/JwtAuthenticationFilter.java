package org.example.demo.config;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.entity.User;
import org.example.demo.mapper.UserMapper;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 把无状态 JWT 转成 Spring Security 的认证上下文。
 * <p>
 * 测评报告 SEC-02/03 的核心整改：<b>令牌只证明"你是谁"，不证明"你能做什么"</b>。
 * 因此这里不再信任 token 里的 role，而是每次请求回查数据库：
 * <ul>
 *   <li>用户必须存在、未删除、status=1（禁用立即失效）；</li>
 *   <li>锁定未到期的不放行；</li>
 *   <li>token 的 ver 必须等于 users.token_version（改密/登出/禁用后旧令牌立即失效）；</li>
 *   <li>角色取数据库当前值，不取 token 声明；</li>
 *   <li>权限按「数据库角色 + 账号级授予/收回」重新计算。</li>
 * </ul>
 * 代价是每请求多两次查询（用户 + 权限）。校园规模可接受，换来的是"禁用/降级即时生效"。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final PermissionService permissionService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = getTokenFromRequest(request);

        if (StringUtils.hasText(token)) {
            try {
                Claims claims = jwtUtil.parseToken(token);
                Long userId = jwtUtil.getUserId(claims);
                Integer tokenVersion = jwtUtil.getTokenVersion(claims);

                User user = userMapper.selectById(userId);
                if (isUsable(user) && versionMatches(user, tokenVersion)) {
                    String role = currentRole(userId);
                    Set<String> permissions = permissionService.effectivePermissions(userId, role);

                    List<GrantedAuthority> authorities = new ArrayList<>(permissions.size() + 1);
                    // ROLE_ 前缀保留：Service 层的数据范围判定仍用到角色语义（如 ADMIN 全库）
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                    for (String code : permissions) {
                        authorities.add(new SimpleGrantedAuthority("PERM:" + code));
                    }

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(userId, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception e) {
                // 令牌无效（签名/过期/缺 exp/issuer 不符）一律当未登录：
                // 受保护接口由 Security 返回 401，公开接口照常放行
                log.debug("令牌校验未通过：{}", e.getMessage());
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isUsable(User user) {
        if (user == null) {
            return false;
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            return false;
        }
        return user.getLockedUntil() == null || !user.getLockedUntil().isAfter(LocalDateTime.now());
    }

    private boolean versionMatches(User user, Integer tokenVersion) {
        int current = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        return tokenVersion != null && tokenVersion == current;
    }

    /**
     * 数据库里的当前角色。多角色时 ADMIN 优先，其余取第一个——
     * 与 AuthUtils.roleOf 的口径保持一致，避免同一用户在两处得到不同角色。
     */
    private String currentRole(Long userId) {
        List<String> roles = userMapper.selectRoleNamesByUserId(userId);
        if (roles.isEmpty()) {
            return "STUDENT";
        }
        return roles.contains("ADMIN") ? "ADMIN" : roles.get(0);
    }

    private String getTokenFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
