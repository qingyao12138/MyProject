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
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // 知识库：超级管理员与部门管理员都可上传/查看本部门资料
                        // （部门管理员只能管本部门的——上传自动打部门标，见 KnowledgeServiceImpl）
                        // 知识库按动作分权：教师只读+上传（待审）、审核员可审核、删除仅超管。
                        // 具体路径规则必须在通配规则之前——requestMatchers 按声明顺序匹配
                        .requestMatchers(HttpMethod.DELETE, "/api/knowledge/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/knowledge/upload")
                                .hasAnyRole("ADMIN", "REVIEWER", "DEPT_ADMIN", "TEACHER")
                        .requestMatchers(HttpMethod.PUT, "/api/knowledge/review/**")
                                .hasAnyRole("ADMIN", "REVIEWER", "DEPT_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/knowledge/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/knowledge/**")
                                .hasAnyRole("ADMIN", "REVIEWER", "DEPT_ADMIN", "TEACHER")
                        // 部门清单：读对所有登录用户开放（学生提交待解答时选部门），
                        // 写（含创建部门管理员账号）仅超级管理员
                        .requestMatchers(HttpMethod.GET, "/api/departments/**").authenticated()
                        .requestMatchers("/api/departments/**").hasRole("ADMIN")
                        // 待解答问题：提交/查看/回答的角色判定在 Service 内（ADMIN 全部 /
                        // DEPT_ADMIN 本部门+公共池 / 学生只看自己），这里只要求登录
                        .requestMatchers("/api/pending-questions/**").authenticated()
                        .requestMatchers("/api/statistics/**").hasAnyRole("ADMIN", "AUDITOR")
                        // 审计日志含操作人、IP、失败原因，属敏感运营数据，仅管理员可查
                        .requestMatchers("/api/operation-logs/**").hasAnyRole("ADMIN", "AUDITOR")
                        // 运行时指标（内存/CPU/接口耗时分布）同样只给管理员看
                        .requestMatchers("/api/system/**").hasAnyRole("ADMIN", "AUDITOR")
                        // 办事导航：学生可查，增删改仅管理员
                        .requestMatchers(HttpMethod.POST, "/api/navigation/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/navigation/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/navigation/**").hasRole("ADMIN")
                        // 反馈列表按角色过滤数据（管理员看全部，学生只看自己），处理动作仅管理员
                        .requestMatchers(HttpMethod.PUT, "/api/feedback/handle/**").hasRole("ADMIN")
                        // 答案评价看板、缺口清单、差评明细都属于运营数据，学生不能看。
                        // 提交评价和查"我评过什么"是所有登录用户都能做的
                        .requestMatchers(HttpMethod.GET,
                                "/api/feedback/answer/stats",
                                "/api/feedback/answer/gaps",
                                "/api/feedback/answer/recent").hasAnyRole("ADMIN", "AUDITOR")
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
