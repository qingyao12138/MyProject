/**\n * Web配置类\n * 用于配置Web相关的设置，包括拦截器、静态资源处理、文件上传等\n * 实现WebMvcConfigurer接口以自定义Spring MVC配置\n */
package org.example.config;

import org.example.interceptor.LoginInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**\n     * 从配置文件中读取头像上传路径，默认值为uploads/avatars/\n     * 用于配置头像文件的存储位置\n     */
    @Value("${user.avatar.upload.path:uploads/avatars/}")
    private String avatarUploadPath;
    
    @Override
    /**\n     * 添加拦截器配置\n     * 注册登录拦截器，对/admin/**路径进行登录验证，但排除登录、注册和静态资源路径\n     * \n     * @param registry 拦截器注册器\n     */
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/admin/**")
                .excludePathPatterns("/login", "/register", "/css/**", "/js/**", "/images/**");
    }
    
    @Override
    /**\n     * 添加资源处理器配置\n     * 配置上传的头像文件映射到静态资源路径，使用户能够通过URL访问上传的头像文件\n     * \n     * @param registry 资源处理器注册器\n     */
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 映射上传的头像文件到静态资源路径
        registry.addResourceHandler("/uploads/avatars/**")
                .addResourceLocations("file:" + avatarUploadPath);
    }
    
    @Bean
    /**\n     * 配置多部分解析器\n     * 用于处理文件上传请求\n     * \n     * @return 标准的Servlet多部分解析器\n     */
    public MultipartResolver multipartResolver() {
        return new StandardServletMultipartResolver();
    }
}