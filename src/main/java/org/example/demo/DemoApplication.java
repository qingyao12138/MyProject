package org.example.demo;

import org.example.demo.config.LocalBootstrapInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(DemoApplication.class);
        // 在容器 refresh 之前把本地依赖（数据库 / Ollama / 重排服务）拉起来。
        // 必须早于 refresh：DataSource 和 pgvector 的 initialize-schema 在刷新期间就要连库。
        // 不需要时用 --rag.bootstrap.enabled=false 关掉，行为与普通 Spring Boot 应用一致。
        app.addInitializers(new LocalBootstrapInitializer());
        app.run(args);
    }

}
