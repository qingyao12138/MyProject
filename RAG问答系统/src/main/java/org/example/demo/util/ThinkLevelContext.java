package org.example.demo.util;

/**
 * 当前请求的思考档位覆盖。
 * <p>
 * 为什么用 ThreadLocal 而不是改接口签名：{@code RagService} 已经有 5 个重载
 * （ask / askStream × 不同参数组合），再为"思考档位"这个纯展示层偏好加一路参数，
 * 会让每个调用点都多一个 {@code null}，而它跟检索、记忆、权限都没有关系，
 * 只是"这一轮要不要让模型多想想"。
 * <p>
 * 放线程上下文里，业务代码在需要的地方读一次即可。注意<b>只在请求线程上读</b>：
 * 流式回答虽然由 Reactor 在别的线程推送，但读值发生在 {@code askStream} 的方法体里
 * （也就是请求线程），读完就变成局部变量往下传，不受 {@link #clear()} 影响。
 * <p>
 * 取值为 {@code off} / {@code low} / {@code medium} / {@code high}；
 * {@code null} 或空串表示沿用 {@code rag.model.think-level} 的配置值。
 */
public final class ThinkLevelContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private ThinkLevelContext() {
    }

    public static void set(String level) {
        if (level == null || level.isBlank()) {
            CURRENT.remove();
            return;
        }
        CURRENT.set(level.trim().toLowerCase());
    }

    /**
     * @return 本次请求指定的档位；没指定时返回 {@code null}
     */
    public static String get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
