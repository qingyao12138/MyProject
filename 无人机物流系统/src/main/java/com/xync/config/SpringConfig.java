package com.xync.config;


import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

//配置 Spring
@Configuration
@Import(MybatisConfig.class)//引入 MybatisConfig
public class SpringConfig {
}
