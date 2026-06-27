package com.xync.config;

import org.springframework.web.filter.CharacterEncodingFilter;
import org.springframework.web.servlet.support.AbstractAnnotationConfigDispatcherServletInitializer;

import javax.servlet.Filter;

//容器启动类
//基于Java EE容器Tomcat，ContainerInitConfig初始化配置
public class ContainerInitConfig extends AbstractAnnotationConfigDispatcherServletInitializer {

    // 配置Spring，返回的数组，表示根配置来初始化应用程序上下文
    //重写了父类的getRootConfigClasses方法
    @Override
    protected Class<?>[] getRootConfigClasses() {
        return new Class[]{SpringConfig.class};
    }
//  配置SpringMVC
    @Override
    protected Class<?>[] getServletConfigClasses() {
        return new Class[]{SpringMvcConfig.class};
    }
//  配置DispatcherServlet
    @Override
    protected String[] getServletMappings() {
        return new String[]{"/"};
    }

    // 配置字符编码过滤器，解决中文乱码
    @Override
    protected Filter[] getServletFilters() {
        CharacterEncodingFilter filter = new CharacterEncodingFilter();
        filter.setEncoding("UTF-8");
        filter.setForceRequestEncoding(true);
        filter.setForceResponseEncoding(true);
        return new Filter[]{filter};
    }
}
