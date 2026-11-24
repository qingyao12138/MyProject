package org.example.demo.config;

import lombok.RequiredArgsConstructor;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // SSE 结束时的 ASYNC 派发与错误页不重复鉴权，否则响应已提交会抛异常
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        // 健康检查必须匿名可访问：监控探活拿不到 token，部署脚本也用它判断
                        // 依赖是否齐（bge-m3 缺失时整个问答链路会静默 400）
                        .requestMatchers("/api/health").permitAll()
                        // 详细健康信息（内部地址/模型名/耗时）只给有 system:view 的角色，
                        // 公开探活只返回总体状态（测评 SEC-14）
                        .requestMatchers("/api/health/details").hasAuthority("PERM:system:view")
                        // ============================================================
                        // 从这里开始全部按权限点判定（PERM:xxx），不再写死角色。
                        // authority 由 JwtAuthenticationFilter 每次请求从库里加载
                        // （角色继承 ∪ 账号授予 − 账号收回），权限配置页保存即生效。
                        // 超级管理员在加载时拿到全部权限码，因此以下规则对超管恒通过。
                        //
                        // 具体路径必须写在通配规则之前——requestMatchers 按声明顺序匹配，
                        // 顺序写反会让"删除文档"落到"查看知识库"的规则上。
                        // ============================================================
                        .requestMatchers("/api/admin/permissions/**")
                                .hasAuthority("PERM:permission:manage")
                        // 权限配置页的「账号权限」标签要选人，需要账号列表；
                        // 只给配置权限而无账号管理权的人也应能读到列表（写入仍归 user:manage）
                        .requestMatchers(HttpMethod.GET, "/api/admin/users", "/api/admin/users/**")
                                .hasAnyAuthority("PERM:user:manage", "PERM:permission:manage")
                        .requestMatchers("/api/admin/**").hasAuthority("PERM:user:manage")
                        // 知识库按动作分权
                        .requestMatchers(HttpMethod.DELETE, "/api/knowledge/**")
                                .hasAuthority("PERM:knowledge:delete")
                        .requestMatchers(HttpMethod.POST, "/api/knowledge/upload")
                                .hasAuthority("PERM:knowledge:upload")
                        .requestMatchers(HttpMethod.PUT, "/api/knowledge/review/**")
                                .hasAuthority("PERM:knowledge:review")
                        // 重建索引 / 清缓存 / 重算摘要：破坏力接近删除，单独一个权限点
                        .requestMatchers(HttpMethod.POST, "/api/knowledge/**")
                                .hasAuthority("PERM:knowledge:manage")
                        .requestMatchers(HttpMethod.GET, "/api/knowledge/**")
                                .hasAuthority("PERM:knowledge:view")
                        // 问答与会话：撤销 chat:ask 后提问会被拦（顶栏 model-info 不拦，
                        // 它只是展示模型名，取不到也不影响功能）
                        .requestMatchers(HttpMethod.POST, "/api/chat/ask", "/api/chat/stream")
                                .hasAuthority("PERM:chat:ask")
                        .requestMatchers("/api/chat/history", "/api/chat/session/**")
                                .hasAuthority("PERM:chat:history")
                        .requestMatchers("/api/memory/**").hasAuthority("PERM:memory:view")
                        .requestMatchers(HttpMethod.GET, "/api/navigation/**")
                                .hasAuthority("PERM:nav:view")
                        .requestMatchers(HttpMethod.POST, "/api/feedback/**")
                                .hasAuthority("PERM:feedback:submit")
                        // 部门清单：读对所有登录用户开放（学生提交待解答时选部门）
                        .requestMatchers(HttpMethod.GET, "/api/departments/**").authenticated()
                        .requestMatchers("/api/departments/**").hasAuthority("PERM:dept:manage")
                        // 待解答：提交需要 pending:submit；回答/关闭需要 pending:answer；
                        // 列表的数据范围（全部 / 本部门+公共池 / 只看自己）在 Service 内判定
                        .requestMatchers(HttpMethod.POST, "/api/pending-questions",
                                "/api/pending-questions/").hasAuthority("PERM:pending:submit")
                        .requestMatchers(HttpMethod.PUT, "/api/pending-questions/**")
                                .hasAuthority("PERM:pending:answer")
                        .requestMatchers("/api/pending-questions/**").authenticated()
                        .requestMatchers("/api/statistics/**").hasAuthority("PERM:stats:view")
                        // 审计日志含操作人、IP、失败原因，属敏感运营数据
                        .requestMatchers("/api/operation-logs/**").hasAuthority("PERM:log:view")
                        // 运行时指标（内存/CPU/接口耗时分布）
                        .requestMatchers("/api/system/**").hasAuthority("PERM:system:view")
                        // 办事导航：学生可查，增删改需 nav:manage
                        .requestMatchers(HttpMethod.POST, "/api/navigation/**")
                                .hasAuthority("PERM:nav:manage")
                        .requestMatchers(HttpMethod.PUT, "/api/navigation/**")
                                .hasAuthority("PERM:nav:manage")
                        .requestMatchers(HttpMethod.DELETE, "/api/navigation/**")
                                .hasAuthority("PERM:nav:manage")
                        // 反馈列表按角色过滤数据（管理员看全部，学生只看自己），处理动作需权限
                        .requestMatchers(HttpMethod.PUT, "/api/feedback/handle/**")
                                .hasAuthority("PERM:feedback:handle")
                        // 答案评价看板、缺口清单、差评明细都属于运营数据。
                        // 提交评价和查"我评过什么"是所有登录用户都能做的
                        .requestMatchers(HttpMethod.GET,
                                "/api/feedback/answer/stats",
                                "/api/feedback/answer/gaps",
                                "/api/feedback/answer/recent").hasAuthority("PERM:feedback:view")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        // 未登录访问受保护接口：返回 401，便于前端跳转登录页
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":401,\"message\":\"未登录或登录已过期\",\"data\":null}");
                        })
                        // 已登录但角色不足：返回 403
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":403,\"message\":\"没有操作权限\",\"data\":null}");
                        })
                )
                // 安全响应头：都是零成本的默认防御。
                // nosniff 防"上传一个 .txt 但内容被当 HTML 执行"，DENY 防被站点外页面套 iframe
                // 做点击劫持，SAME_ORIGIN 避免 URL 里的会话信息通过 Referer 外泄
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000)))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 允许的跨域来源，逗号分隔，可用 `APP_CORS_ALLOWED_ORIGINS` 覆盖。
     *
     * <p>原来写死 `localhost:5173`：换端口、换域名、用局域网 IP 访问全都会被拦，
     * 而且报的是 403 "没有权限"，看起来像权限问题、实际是 CORS——排查过一次就够了。
     */
    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
