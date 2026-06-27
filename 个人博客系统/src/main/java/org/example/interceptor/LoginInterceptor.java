/**\n * 登录拦截器\n * 用于拦截需要登录才能访问的请求路径，主要保护/admin/**路径下的资源\n * 实现HandlerInterceptor接口，在请求处理前进行登录验证\n */
package org.example.interceptor;

import org.example.entity.User;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

public class LoginInterceptor implements HandlerInterceptor {

    @Override
    /**\n     * 预处理方法，在请求处理前执行\n     * 检查用户是否已登录，如果未登录则重定向到登录页面\n     * \n     * @param request HTTP请求对象\n     * @param response HTTP响应对象\n     * @param handler 处理请求的处理器对象\n     * @return 如果用户已登录或请求路径不需要登录验证则返回true，否则返回false\n     * @throws Exception 处理过程中可能出现的异常\n     */
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) throws Exception {
        // 获取请求的URI
        String uri = request.getRequestURI();
        // 获取上下文路径
        String contextPath = request.getContextPath();

        // 检查请求路径是否以/admin开头
        if (uri.startsWith(contextPath + "/admin")) {
            // 获取会话对象（不创建新会话）
            HttpSession session = request.getSession(false);
            if (session != null) {
                // 从会话中获取当前用户信息
                Object user = session.getAttribute("currentUser");
                // 检查用户是否已登录
                if (user instanceof User) {
                    // 用户已登录，允许请求继续
                    return true;
                }
            }
            // 用户未登录，重定向到登录页面
            response.sendRedirect(contextPath + "/login");
            // 请求被拦截，不继续执行
            return false;
        }
        // 请求路径不需要登录验证，允许请求继续
        return true;
    }
}