package org.example.demo;

import org.example.demo.config.ApiSecurityRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 接口鉴权覆盖率检查：**每个对外接口都必须有一条显式规则**。
 * <p>
 * 背景：`SecurityConfig` 的兜底是 `anyRequest().authenticated()`——新加一个 Controller
 * 如果忘了写规则，接口会「登录即可访问」，既不报错也不告警，评审时很难发现。
 * 这个测试把所有 `@RestController` 的映射扫出来，逐条和 `ApiSecurityRules` 比对，
 * 只要有一个接口没有对应规则就失败，并把清单打出来。
 * <p>
 * 它还能发现**规则被遮蔽**：Spring Security 按顺序匹配，若前面的规则更宽
 * （例如 `POST /api/knowledge/**` 写在 `POST /api/knowledge/upload` 之前），
 * 后面那条永远不生效，等于权限要求被悄悄放宽。
 */
@DisplayName("接口鉴权覆盖率")
class ApiSecurityCoverageTest {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    /** 一个接口：方法 + 完整路径 */
    private record Endpoint(String httpMethod, String path) {
        @Override
        public String toString() {
            return httpMethod + " " + path;
        }
    }

    @Test
    @DisplayName("所有 /api 接口都被 ApiSecurityRules 显式覆盖")
    void everyEndpointHasExplicitRule() {
        List<Endpoint> endpoints = scanEndpoints();
        assertTrue(endpoints.size() > 20, "扫描到的接口太少，说明扫描逻辑失效了：" + endpoints.size());

        List<String> uncovered = new ArrayList<>();
        for (Endpoint endpoint : endpoints) {
            if (isPublic(endpoint) || isHealthDetails(endpoint)) {
                continue;
            }
            boolean covered = ApiSecurityRules.RULES.stream()
                    .anyMatch(rule -> ruleMatches(rule, endpoint));
            if (!covered) {
                uncovered.add(endpoint.toString());
            }
        }

        assertTrue(uncovered.isEmpty(),
                "以下接口没有显式鉴权规则，会退化成「登录即可访问」：\n  "
                        + String.join("\n  ", uncovered)
                        + "\n请在 ApiSecurityRules.RULES 里补一条（登录即可也要写 loginOnly）");
    }

    @Test
    @DisplayName("没有规则被前面的宽规则遮蔽")
    void noRuleIsShadowed() {
        List<String> shadowed = new ArrayList<>();
        List<ApiSecurityRules.Rule> rules = ApiSecurityRules.RULES;

        for (int i = 0; i < rules.size(); i++) {
            ApiSecurityRules.Rule later = rules.get(i);
            for (int j = 0; j < i; j++) {
                ApiSecurityRules.Rule earlier = rules.get(j);
                // 只有「方法范围不小于后者」的规则才可能遮蔽后者：
                //   - 前者不限方法（ANY）→ 覆盖所有动词，会遮蔽
                //   - 前者限定方法、后者也限同一种 → 会遮蔽
                //   - 前者限定方法、后者不限（ANY）→ 只覆盖那一个动词，不算遮蔽
                boolean earlierIsBroaderMethod =
                        earlier.method() == null
                                || (later.method() != null && earlier.method() == later.method());
                if (!earlierIsBroaderMethod) {
                    continue;
                }
                for (String pattern : later.patterns()) {
                    String sample = samplePath(pattern);
                    boolean earlierCovers = false;
                    for (String earlierPattern : earlier.patterns()) {
                        if (MATCHER.match(earlierPattern, sample)) {
                            earlierCovers = true;
                            break;
                        }
                    }
                    if (earlierCovers) {
                        shadowed.add(describe(earlier) + "  遮蔽了  " + describe(later));
                        break;
                    }
                }
            }
        }

        assertTrue(shadowed.isEmpty(),
                "规则的顺序有问题（按声明顺序匹配，宽规则必须在后）：\n  "
                        + String.join("\n  ", shadowed));
    }

    /* ---------------- 工具 ---------------- */

    private static String describe(ApiSecurityRules.Rule rule) {
        return (rule.method() == null ? "ANY" : rule.method().name()) + " "
                + String.join(",", rule.patterns()) + " → "
                + (rule.authorities().length == 0 ? "登录即可" : String.join("|", rule.authorities()));
    }

    private static boolean ruleMatches(ApiSecurityRules.Rule rule, Endpoint endpoint) {
        if (rule.method() != null
                && !rule.method().name().equalsIgnoreCase(endpoint.httpMethod())) {
            return false;
        }
        for (String pattern : rule.patterns()) {
            if (MATCHER.match(pattern, endpoint.path())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPublic(Endpoint endpoint) {
        return ApiSecurityRules.PUBLIC_PATTERNS.stream()
                .anyMatch(pattern -> MATCHER.match(pattern, endpoint.path()));
    }

    private static boolean isHealthDetails(Endpoint endpoint) {
        return MATCHER.match(ApiSecurityRules.HEALTH_DETAILS, endpoint.path());
    }

    /** 把 `/x/**` 换成一个具体样本，`{id}` 换成 1，用于「会不会被前面的规则吃掉」的判断 */
    private static String samplePath(String pattern) {
        String sample = pattern.replace("/**", "/__sample__")
                .replaceAll("\\{[^/]+}", "1");
        return sample;
    }

    private static List<Endpoint> scanEndpoints() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        Set<BeanDefinition> beans = scanner.findCandidateComponents("org.example.demo.controller");

        List<Endpoint> endpoints = new ArrayList<>();
        for (BeanDefinition bean : beans) {
            Class<?> controller;
            try {
                controller = Class.forName(bean.getBeanClassName());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("扫描到无法加载的控制器：" + bean.getBeanClassName(), e);
            }
            String prefix = classPrefix(controller);
            for (Method method : controller.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                String[] paths = mapping.path().length > 0 ? mapping.path() : mapping.value();
                String[] verbs = verbsOf(mapping);
                if (paths.length == 0) {
                    paths = new String[]{""};
                }
                for (String path : paths) {
                    for (String verb : verbs) {
                        endpoints.add(new Endpoint(verb, normalize(prefix + path)));
                    }
                }
            }
        }
        endpoints.sort(Comparator.comparing(Endpoint::toString));
        return endpoints;
    }

    private static String classPrefix(Class<?> controller) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
        if (mapping == null) {
            return "";
        }
        String[] paths = mapping.path().length > 0 ? mapping.path() : mapping.value();
        return paths.length == 0 ? "" : paths[0];
    }

    private static String[] verbsOf(RequestMapping mapping) {
        RequestMethod[] methods = mapping.method();
        if (methods.length == 0) {
            return new String[]{"ANY"};
        }
        String[] verbs = new String[methods.length];
        for (int i = 0; i < methods.length; i++) {
            verbs[i] = methods[i].name().toUpperCase(Locale.ROOT);
        }
        return verbs;
    }

    private static String normalize(String path) {
        if (path.isEmpty()) {
            return "/";
        }
        String result = path.startsWith("/") ? path : "/" + path;
        while (result.length() > 1 && result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
