package org.example.demo.config;

import lombok.Data;

/**
 * 本地依赖自举配置（application.yml 中的 rag.bootstrap.*）。
 * <p>
 * 不注册成 Bean：它在 Spring 容器 refresh 之前就要被读取，
 * 那时 Bean 工厂还没建好，只能用 Binder 直接从 Environment 绑定一份临时对象。
 */
@Data
public class BootstrapProperties {

    /**
     * 总开关。<b>默认关闭</b>。
     * <p>
     * 开启后会在 Spring 容器 refresh 之前 spawn 出 docker compose / ollama serve /
     * npm run dev，启动可能阻塞数分钟，且子进程与 JVM 生命周期绑死——
     * 对「宿舍一键演示」很方便，对「可部署的系统」是负担。
     * <p>
     * 需要一键拉起本地依赖时显式开启：
     * {@code java -jar app.jar --rag.bootstrap.enabled=true}。
     * 容器部署不需要它（docker-compose 已经把各依赖作为独立服务启动）。
     */
    private boolean enabled = false;

    private Postgres postgres = new Postgres();

    private Ollama ollama = new Ollama();

    private Rerank rerank = new Rerank();

    private Ocr ocr = new Ocr();

    private Frontend frontend = new Frontend();

    @Data
    public static class Postgres {
        private boolean enabled = true;
        /** 容器名，与 docker-compose.yml 里的 container_name 对应 */
        private String container = "rag-postgres";
        /** 容器不存在时用这个目录执行 docker compose up -d postgres */
        private String composeDir = ".";
        /** Docker Desktop 可执行文件；留空则只尝试 docker start，不尝试拉起桌面端 */
        private String dockerDesktop = "";
        private int timeoutSeconds = 90;
    }

    @Data
    public static class Ollama {
        private boolean enabled = true;
        private String binary = "ollama";
        /**
         * 模型目录。留空则沿用系统环境变量 OLLAMA_MODELS；
         * 模型不在默认目录时必须在这里指定，否则 serve 起来也找不到 bge-m3。
         */
        private String modelsDir = "";
        /** 启动后校验对话/向量模型是否已下载，缺了只告警（自动 pull 动辄数 GB，不代劳） */
        private boolean checkModels = true;
        private int timeoutSeconds = 60;
    }

    @Data
    public static class Rerank {
        private boolean enabled = true;
        /** python 解释器；留空则按「专用 venv → 项目 .venv → PATH」顺序自动探测 */
        private String python = "";
        private String script = "tools/rerank_server.py";
        private int timeoutSeconds = 120;
    }

    @Data
    public static class Ocr {
        private boolean enabled = true;
        /** python 解释器；留空则按「专用 venv → 项目 .venv → PATH」顺序自动探测 */
        private String python = "";
        private String script = "tools/ocr_server.py";
        /** 首次启动要 import onnxruntime 和模型，冷启比重排慢，给足余量 */
        private int timeoutSeconds = 90;
    }

    @Data
    public static class Frontend {
        private boolean enabled = true;
        /** Vite dev server 端口；会用 --strictPort 固定，被占用时直接失败而不是漂到 5174 */
        private int port = 5173;
        /** 前端工程目录，留空自动定位 */
        private String dir = "frontend";
        /** npm 命令；Windows 下会自动套一层 cmd /c */
        private String npm = "npm";
        private int timeoutSeconds = 120;
        /** 启动完成后自动打开浏览器（答辩演示方便，平时建议关掉） */
        private boolean openBrowser = false;
    }
}
