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
                // 用块形式（而不是链式表达式）：规则表要循环消费，中间还有分支
                .authorizeHttpRequests(auth -> {
                    // SSE 结束时的 ASYNC 派发与错误页不重复鉴权，否则响应已提交会抛异常
                    auth.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll();
                    // 登录注册必须匿名；健康检查给监控探活与部署脚本用
                    auth.requestMatchers("/api/auth/**").permitAll();
                    auth.requestMatchers("/api/health").permitAll();
                    // 详细健康信息（内部地址/模型名/耗时）只给有 system:view 的角色，
                    // 公开探活只返回总体状态（测评 SEC-14）
                    auth.requestMatchers(ApiSecurityRules.HEALTH_DETAILS)
                            .hasAuthority(ApiSecurityRules.HEALTH_DETAILS_AUTHORITY);

                    // ============================================================
                    // 接口级规则见 ApiSecurityRules（单表，顺序即优先级）。
                    // authority 由 JwtAuthenticationFilter 每次请求从库里加载
                    // （角色继承 ∪ 账号授予 − 账号收回），权限配置页保存即生效。
                    // 超级管理员在加载时拿到全部权限码，因此以下规则对超管恒通过。
                    //
                    // 把规则做成数据而不是写死在这里，是为了让 ApiSecurityCoverageTest
                    // 能拿它和所有 @RestController 的映射比对：新增接口忘了写规则会测试失败，
                    // 而不是悄悄退化成 anyRequest().authenticated()（登录即可访问）。
                    // ============================================================
                    for (ApiSecurityRules.Rule rule : ApiSecurityRules.RULES) {
                        var url = rule.method() == null
                                ? auth.requestMatchers(rule.patterns())
                                : auth.requestMatchers(rule.method(), rule.patterns());
                        String[] authorities = rule.authorities();
                        if (authorities.length == 0) {
                            url.authenticated();
                        } else if (authorities.length == 1) {
                            url.hasAuthority(authorities[0]);
                        } else {
                            url.hasAnyAuthority(authorities);
                        }
                    }
                    // 兜底：表里没覆盖的路径只要求登录。正常情况下不该有业务接口落在这里
                    auth.anyRequest().authenticated();
                })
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
