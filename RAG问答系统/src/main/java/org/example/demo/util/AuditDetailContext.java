package org.example.demo.util;

/**
 * 把「业务方法算出的可读变更摘要」交给审计切面落库。
 * <p>
 * 审计切面默认把接口参数序列化成 detail，但权限、角色这类操作的参数是
 * id / 矩阵，读起来是一串数字，回答不了"到底改了什么"。业务方法在执行完
 * 变更后把差异写进这里，切面优先用它作为 detail。
 *
 * <p>使用约定（很重要）：
 * <ul>
 *   <li>只在<b>变更成功之后</b>写；失败时不要写，切面会退回用参数摘要。</li>
 *   <li>写进这里的内容会原样进审计表，<b>不要放密码、令牌等敏感值</b>。</li>
 *   <li>切面在每次请求结束时 {@link #clear()}，不会跨请求泄漏到线程池里的下一个请求。</li>
 * </ul>
 */
public final class AuditDetailContext {

    private static final ThreadLocal<String> DETAIL = new ThreadLocal<>();

    private AuditDetailContext() {
    }

    public static void set(String detail) {
        DETAIL.set(detail);
    }

    public static String get() {
        return DETAIL.get();
    }

    public static void clear() {
        DETAIL.remove();
    }
}
