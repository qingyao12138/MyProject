package org.example.config;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Spring主配置类
 * 用于组件扫描
 */
@Configuration
@ComponentScan(basePackages = "org.example")
public class SpringConfig {
    
}