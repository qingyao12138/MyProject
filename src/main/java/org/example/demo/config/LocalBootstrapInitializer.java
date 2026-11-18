package org.example.demo.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地依赖自举：让 {@code DemoApplication} 一个入口就能把整套环境带起来。
 * <p>
 * 这个系统的完整链路需要三样外部依赖：PostgreSQL（Docker）、Ollama、bge-reranker 重排服务。
 * 以前每次开机要按文档手动敲三条命令，漏一条就会撞上启动失败或静默降级。这里在
 * Spring 容器 refresh <b>之前</b>做三件事：
 * <ol>
 *   <li>端口探测：依次看 5432 / 11434 / 8010，通的直接跳过（常驻环境下总耗时 &lt; 0.5s）；</li>
 *   <li>不通则按组件各自的启动方式拉起来，再等端口就绪；</li>
 *   <li>本次启动拉起的 ollama / 重排进程登记到 shutdown hook，JVM 退出时一并回收。</li>
 * </ol>
 * <p>
 * 为什么必须是 refresh 之前：DataSource、Spring AI 的 pgvector initialize-schema 都在
 * 容器刷新期间就要连库，等 ApplicationRunner 再起数据库已经晚了。
 * <p>
 * 边界（有意为之）：
 * <ul>
 *   <li>只对 localhost / 127.0.0.1 生效。连远程库或远程 ollama 时自动跳过，
 *       避免在别人的部署环境里乱起本机进程。</li>
 *   <li>数据库起不来直接抛异常终止启动。与其让 Hikari 等 30 秒再甩一堆栈，
 *       不如立刻给出「Docker Desktop 没开 / compose 文件路径不对」这种能看懂的提示。</li>
 *   <li>ollama 和重排服务起不来只告警。它们有降级路径（纯向量 + 特征重排），
 *       不该因为一个可选项拖垮整个应用。</li>
 * </ul>
 */
@Slf4j
public class LocalBootstrapInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String TAG = "[本地依赖]";

    /** docker 命令本身也可能卡住（守护进程没响应），给它一个上限 */
    private static final long DOCKER_CMD_TIMEOUT_SECONDS = 15;

    /** 本次启动拉起的子进程，JVM 退出时回收 */
    private static final List<Process> MANAGED = new CopyOnWriteArrayList<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Process p : MANAGED) {
                // 先收子进程：npm 会派生 node，只杀 cmd 会留下孤儿 dev server
                p.descendants().forEach(h -> {
                    h.destroy();
                    if (h.isAlive()) {
                        h.destroyForcibly();
                    }
                });
                p.destroy();
                if (p.isAlive()) {
                    p.destroyForcibly();
                }
            }
    }, "bootstrap-shutdown"));
    }

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        Environment env = context.getEnvironment();
        BootstrapProperties props = Binder.get(env)
                .bind("rag.bootstrap", Bindable.of(BootstrapProperties.class))
                .orElseGet(BootstrapProperties::new);
        if (!props.isEnabled()) {
            log.info("{}自举已关闭（rag.bootstrap.enabled=false），外部依赖需自行准备", TAG);
            return;
        }

        long start = System.currentTimeMillis();
        ensurePostgres(env, props.getPostgres());
        ensureOllama(env, props.getOllama());
        ensureRerank(env, props.getRerank());
        ensureOcr(env, props.getOcr());
        ensureFrontend(props.getFrontend());
        log.info("{}依赖检查完成，累计耗时 {}ms", TAG, System.currentTimeMillis() - start);
    }

    // ------------------------------------------------------------------ PostgreSQL

    private void ensurePostgres(Environment env, BootstrapProperties.Postgres props) {
        if (!props.isEnabled()) {
            return;
        }
        String container = nvl(props.getContainer(), "rag-postgres");
        Endpoint ep = parseJdbc(env.getProperty("spring.datasource.url"));
        if (ep == null || !isLoopback(ep.host())) {
            log.info("{}数据库不在本机（{}），跳过自举", TAG, ep == null ? "地址未配置" : ep.host());
            return;
        }
        if (portOpen(ep.host(), ep.port())) {
            log.debug("{}数据库已在 {}:{} 监听", TAG, ep.host(), ep.port());
            return;
        }

        log.info("{}数据库端口 {}:{} 未监听，尝试拉起容器 {}", TAG, ep.host(), ep.port(), container);
        if (!dockerReady(props)) {
            throw new IllegalStateException(
                    "数据库未启动且 Docker 不可用。请先打开 Docker Desktop，"
                            + "或手动执行 docker compose up -d postgres");
        }

        // compose up 是幂等的：容器已停止会被启动，已运行则什么都不做
        String composeDirProp = nvl(props.getComposeDir(), ".");
        Path composeDir = Path.of(composeDirProp).toAbsolutePath().normalize();
        if (".".equals(composeDirProp) || !Files.isDirectory(composeDir)) {
            // IDEA 的 working directory 不一定是模块根（打开的是父项目时会是上层目录），
            // 默认值就按 docker-compose.yml 的实际位置来定位
            Path composeFile = locate("docker-compose.yml");
            if (Files.isRegularFile(composeFile)) {
                composeDir = composeFile.getParent();
            }
        }
        Result up = Files.isDirectory(composeDir)
                ? run(composeDir, List.of("docker", "compose", "up", "-d", "postgres"), DOCKER_CMD_TIMEOUT_SECONDS * 6)
                : new Result(-1, "compose 目录不存在: " + composeDir);
        if (up.exit() != 0) {
            log.warn("{}docker compose up 未成功（exit={}），退回 docker start {}", TAG, up.exit(), container);
            Result startRet = run(null, List.of("docker", "start", container), DOCKER_CMD_TIMEOUT_SECONDS);
            if (startRet.exit() != 0) {
                throw new IllegalStateException("容器 " + container + " 启动失败："
                        + firstLine(startRet.output()) + "。请检查 docker-compose.yml 与容器名");
            }
        }

        if (!awaitPort(ep.host(), ep.port(), props.getTimeoutSeconds())) {
            throw new IllegalStateException("数据库容器已启动，但 " + ep.host() + ":" + ep.port()
                    + " 在 " + props.getTimeoutSeconds() + " 秒内仍未就绪。"
                    + "首次初始化或数据卷损坏时请查看 docker logs " + container);
        }
        log.info("{}数据库就绪（{}:{}）", TAG, ep.host(), ep.port());
    }

    /** docker 守护进程是否可用；不可用时尝试拉起 Docker Desktop 并等待 */
    private boolean dockerReady(BootstrapProperties.Postgres props) {
        if (run(null, List.of("docker", "info", "--format", "{{.ServerVersion}}"), DOCKER_CMD_TIMEOUT_SECONDS).exit() == 0) {
            return true;
        }
        String desktop = props.getDockerDesktop();
        if (isBlank(desktop) || !Files.isExecutable(Path.of(desktop))) {
            return false;
        }
        log.info("{}Docker 守护进程未响应，尝试启动 Docker Desktop", TAG);
        try {
            new ProcessBuilder(desktop)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException e) {
            log.warn("{}启动 Docker Desktop 失败：{}", TAG, e.getMessage());
            return false;
        }
        for (int i = 0; i < 60; i++) {
            sleep(2000);
            if (run(null, List.of("docker", "info", "--format", "{{.ServerVersion}}"), DOCKER_CMD_TIMEOUT_SECONDS).exit() == 0) {
                log.info("{}Docker Desktop 已就绪（等待 {}s）", TAG, i * 2);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ Ollama

    private void ensureOllama(Environment env, BootstrapProperties.Ollama props) {
        if (!props.isEnabled()) {
            return;
        }
        Endpoint ep = parseUrl(env.getProperty("spring.ai.ollama.base-url", "http://localhost:11434"), 11434);
        if (ep == null || !isLoopback(ep.host())) {
            log.info("{}Ollama 不在本机（{}），跳过自举", TAG, ep == null ? "地址未配置" : ep.host());
            return;
        }
        if (portOpen(ep.host(), ep.port())) {
            if (props.isCheckModels()) {
                checkModels(env, ep);
            }
            return;
        }

        String modelsDir = resolveModelsDir(props.getModelsDir());
        log.info("{}Ollama 端口 {}:{} 未监听，启动 {}", TAG, ep.host(), ep.port(), props.getBinary());
        Map<String, String> extraEnv = new LinkedHashMap<>();
        if (!isBlank(modelsDir)) {
            extraEnv.put("OLLAMA_MODELS", modelsDir);
        }
        try {
            Process p = spawn(List.of(props.getBinary(), "serve"), extraEnv, logFile("ollama.log"));
            MANAGED.add(p);
        } catch (IOException e) {
            log.warn("{}启动 Ollama 失败（{}），问答与向量化将不可用。"
                    + "请确认 {} 在 PATH 中，或修改 rag.bootstrap.ollama.binary", TAG, e.getMessage(), props.getBinary());
            return;
        }

        if (!awaitPort(ep.host(), ep.port(), props.getTimeoutSeconds())) {
            log.warn("{}Ollama 在 {} 秒内未就绪，日志见 logs/ollama.log", TAG, props.getTimeoutSeconds());
            return;
        }
        log.info("{}Ollama 就绪（{}:{}，模型目录 {}）", TAG, ep.host(), ep.port(),
                isBlank(modelsDir) ? "默认（~/.ollama）" : modelsDir);
        if (props.isCheckModels()) {
            checkModels(env, ep);
        }
    }

    /**
     * 解析 Ollama 模型目录。
     * <p>
     * 显式配置优先；未配置时退回项目内的 {@code ollama_data/models}——模型跟着仓库走，
     * 换机器只拷目录、不用再改 yml（早期版本这里是写死的绝对路径，换盘符就失效）。
     * 两处都没有就返回空串，交给 Ollama 用它默认的 {@code ~/.ollama}。
     */
    private String resolveModelsDir(String configured) {
        if (!isBlank(configured)) {
            return Path.of(configured).toAbsolutePath().normalize().toString();
        }
        Path local = locate("ollama_data/models");
        // 必须有 manifests/blobs 才算真模型目录：空目录会把 Ollama 指到「有目录没模型」的地方，
        // 症状是 serve 正常、pull 也正常，但已有模型看不见
        if (Files.isDirectory(local.resolve("manifests")) || Files.isDirectory(local.resolve("blobs"))) {
            return local.toString();
        }
        return "";
    }

    /** 校验对话模型与向量模型是否已下载。缺模型时 Ollama 会返回 404，但报错信息很绕，这里提前说清楚 */
    private void checkModels(Environment env, Endpoint ep) {
        String chatModel = env.getProperty("spring.ai.ollama.chat.model", "qwen2.5:7b");
        String embedModel = env.getProperty("spring.ai.ollama.embedding.model", "bge-m3");
        String tags = httpGet("http://" + ep.host() + ":" + ep.port() + "/api/tags");
        if (tags == null) {
            return;
        }
        for (String model : List.of(chatModel, embedModel)) {
            // tags 里的名字形如 bge-m3:latest，按前缀包含判断即可
            if (!tags.contains("\"" + model) && !tags.contains(model + ":")) {
                log.warn("{}Ollama 中找不到模型 {}，请先执行 ollama pull {}（或检查 OLLAMA_MODELS 指向的目录）",
                        TAG, model, model);
            }
        }
    }

    // ------------------------------------------------------------------ Reranker

    private void ensureRerank(Environment env, BootstrapProperties.Rerank props) {
        if (!props.isEnabled()) {
            return;
        }
        Endpoint ep = parseUrl(env.getProperty("rag.hybrid.rerank.model-url", "http://127.0.0.1:8010/rerank"), 8010);
        if (ep == null || !isLoopback(ep.host())) {
            log.info("{}重排服务不在本机（{}），跳过自举", TAG, ep == null ? "地址未配置" : ep.host());
            return;
        }
        if (portOpen(ep.host(), ep.port())) {
            return;
        }

        Path script = locate(nvl(props.getScript(), "tools/rerank_server.py"));
        if (!Files.isRegularFile(script)) {
            log.warn("{}找不到重排服务脚本 {}，问答将使用特征重排", TAG, script);
            return;
        }

        log.info("{}重排服务端口 {}:{} 未监听，尝试启动 {}", TAG, ep.host(), ep.port(), script.getFileName());
        for (String python : pythonCandidates(props.getPython())) {
            Process p = tryStartSidecar(python, script, "rerank.log");
            if (p == null) {
                continue;
            }
            if (awaitPort(ep.host(), ep.port(), props.getTimeoutSeconds())) {
                MANAGED.add(p);
                log.info("{}重排服务就绪（{}:{}，解释器 {}）", TAG, ep.host(), ep.port(), python);
                return;
            }
            log.warn("{}用 {} 启动后 {} 秒内未监听，换下一个解释器（日志见 logs/rerank.log）",
                    TAG, python, props.getTimeoutSeconds());
            p.destroy();
        }
        log.warn("{}重排服务未能启动，问答将使用特征重排（不影响功能，只是少一层神经重排）", TAG);
    }

    // ------------------------------------------------------------------ OCR

    /**
     * 扫描件 OCR 服务。
     * <p>
     * 和重排不同，它挂掉不影响检索与生成，只影响「上传扫描件」这一条路——
     * 所以失败只告警，绝不阻断启动。
     */
    private void ensureOcr(Environment env, BootstrapProperties.Ocr props) {
        if (!props.isEnabled()) {
            return;
        }
        Endpoint ep = parseUrl(env.getProperty("rag.ocr.url", "http://127.0.0.1:8011/ocr"), 8011);
        if (ep == null || !isLoopback(ep.host())) {
            log.info("{}OCR 服务不在本机（{}），跳过自举", TAG, ep == null ? "地址未配置" : ep.host());
            return;
        }
        if (portOpen(ep.host(), ep.port())) {
            return;
        }

        Path script = locate(nvl(props.getScript(), "tools/ocr_server.py"));
        if (!Files.isRegularFile(script)) {
            log.warn("{}找不到 OCR 脚本 {}，上传扫描件将入库为空", TAG, script);
            return;
        }

        log.info("{}OCR 服务端口 {}:{} 未监听，尝试启动 {}", TAG, ep.host(), ep.port(), script.getFileName());
        for (String python : pythonCandidates(props.getPython())) {
            Process p = tryStartSidecar(python, script, "ocr.log");
            if (p == null) {
                continue;
            }
            if (awaitPort(ep.host(), ep.port(), props.getTimeoutSeconds())) {
                MANAGED.add(p);
                log.info("{}OCR 服务就绪（{}:{}，解释器 {}）", TAG, ep.host(), ep.port(), python);
                return;
            }
            log.warn("{}用 {} 启动后 {} 秒内未监听，换下一个解释器（日志见 logs/ocr.log）",
                    TAG, python, props.getTimeoutSeconds());
            p.destroy();
        }
        log.warn("{}OCR 服务未能启动，上传扫描件将以空白正文入库（已有文档的问答不受影响）", TAG);
    }

    /** 起进程并观察几秒：解释器不存在或缺依赖时会立刻退出，这时换下一个候选 */
    private Process tryStartSidecar(String python, Path script, String logName) {
        try {
            Map<String, String> extraEnv = new LinkedHashMap<>();
            extraEnv.put("PYTHONIOENCODING", "utf-8");
            Process p = spawn(List.of(python, script.toString()), extraEnv, logFile(logName));
            if (p.waitFor(5, TimeUnit.SECONDS)) {
                log.debug("{}候选解释器 {} 退出（exit={}），跳过", TAG, python, p.exitValue());
                return null;
            }
            return p;
        } catch (IOException e) {
            log.debug("{}候选解释器 {} 不可用：{}", TAG, python, e.getMessage());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private List<String> pythonCandidates(String configured) {
        List<String> list = new ArrayList<>();
        if (configured != null && !configured.isBlank()) {
            list.add(configured);
            return list;
        }
        String home = System.getProperty("user.home", "");
        String cwd = System.getProperty("user.dir", ".");
        // 本项目重排服务的依赖装在专用 venv 里，优先级最高
        list.add(Path.of(home, ".workbuddy", "binaries", "python", "envs", "rerank", "Scripts", "python.exe").toString());
        list.add(Path.of(home, ".workbuddy", "binaries", "python", "envs", "rerank", "bin", "python").toString());
        list.add(Path.of(cwd, ".venv", "Scripts", "python.exe").toString());
        list.add(Path.of(cwd, ".venv", "bin", "python").toString());
        list.add("python");
        list.add("python3");
        return list;
    }

    // ------------------------------------------------------------------ 前端

    /**
     * 拉起 Vite dev server。
     * <p>
     * 只做「起 dev server」这一种：不替你 {@code npm install}（几百个包，动辄几分钟，
     * 启动流程里干这个不合适），也不替你 {@code npm run build}。依赖没装就明确提示。
     * 端口用 {@code --strictPort} 钉死，避免 5173 被占时 Vite 悄悄漂到 5174、
     * 而这边还在等 5173。
     */
    private void ensureFrontend(BootstrapProperties.Frontend props) {
        if (!props.isEnabled()) {
            return;
        }
        int port = props.getPort();
        if (anyPortOpen(port)) {
            log.info("{}前端已在 http://localhost:{} 运行，跳过自举", TAG, port);
            return;
        }

        Path dir = locate(nvl(props.getDir(), "frontend"));
        if (!Files.isDirectory(dir)) {
            log.info("{}未找到前端工程目录 {}，跳过", TAG, dir);
            return;
        }
        if (!Files.isDirectory(dir.resolve("node_modules"))) {
            log.warn("{}前端依赖未安装：{} 下没有 node_modules，请先在该目录执行 npm install", TAG, dir);
            return;
        }

        String npm = nvl(props.getNpm(), "npm");
        List<String> args = List.of("run", "dev", "--", "--port", String.valueOf(port), "--strictPort");
        List<String> cmd = new ArrayList<>();
        if (isWindows()) {
            // Windows 上 npm 是 npm.cmd，CreateProcess 不认 PATHEXT，必须经 cmd 转发
            cmd.add("cmd");
            cmd.add("/c");
            cmd.add(npm);
        } else {
            cmd.add(npm);
        }
        cmd.addAll(args);

        log.info("{}前端端口 {} 未监听，启动 {}", TAG, port, String.join(" ", cmd));
        try {
            Process p = spawn(cmd, dir, Map.of(), logFile("frontend.log"));
            MANAGED.add(p);
            if (!awaitAnyPort(port, props.getTimeoutSeconds())) {
                log.warn("{}前端在 {} 秒内未就绪，日志见 logs/frontend.log", TAG, props.getTimeoutSeconds());
                return;
            }
            log.info("{}前端就绪 → http://localhost:{}", TAG, port);
            if (props.isOpenBrowser()) {
                browse("http://localhost:" + port);
            }
        } catch (IOException e) {
            log.warn("{}启动前端失败：{}（检查 {} 是否在 PATH 中，或改 rag.bootstrap.frontend.npm）",
                    TAG, e.getMessage(), npm);
        }
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private void browse(String url) {
        try {
            java.awt.Desktop desktop = java.awt.Desktop.isDesktopSupported() ? java.awt.Desktop.getDesktop() : null;
            if (desktop != null && desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(java.net.URI.create(url));
            }
        } catch (Exception e) {
            log.debug("{}打开浏览器失败：{}", TAG, e.getMessage());
        }
    }

    // ------------------------------------------------------------------ 工具

    private record Endpoint(String host, int port) {
    }

    private static String nvl(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record Result(int exit, String output) {
    }

    /** jdbc:postgresql://host:5432/db */
    private static final Pattern JDBC = Pattern.compile("jdbc:postgresql://([^:/?]+)(?::(\\d+))?", Pattern.CASE_INSENSITIVE);

    private Endpoint parseJdbc(String url) {
        if (url == null) {
            return null;
        }
        Matcher m = JDBC.matcher(url);
        if (!m.find()) {
            return null;
        }
        int port = m.group(2) == null ? 5432 : Integer.parseInt(m.group(2));
        return new Endpoint(m.group(1), port);
    }

    private Endpoint parseUrl(String url, int defaultPort) {
        if (url == null) {
            return null;
        }
        try {
            java.net.URI uri = java.net.URI.create(url);
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            return new Endpoint(host, uri.getPort() > 0 ? uri.getPort() : defaultPort);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean isLoopback(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        return "localhost".equals(h) || "127.0.0.1".equals(h) || "::1".equals(h) || "0.0.0.0".equals(h);
    }

    private boolean portOpen(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 800);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private boolean awaitPort(String host, int port, int timeoutSeconds) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            if (portOpen(host, port)) {
                return true;
            }
            sleep(500);
        }
        return portOpen(host, port);
    }

    /**
     * 同时试 IPv4 与 IPv6 环回。
     * <p>
     * Vite 默认只监听 localhost，在 Windows 上常常解析成 ::1 而**不监听 127.0.0.1**。
     * 只探测 127.0.0.1 会误判成「没起来」，白等到超时（这边 curl localhost 却是 200）。
     */
    private boolean anyPortOpen(int port) {
        for (String host : List.of("127.0.0.1", "::1", "localhost")) {
            if (portOpen(host, port)) {
                return true;
            }
        }
        return false;
    }

    private boolean awaitAnyPort(int port, int timeoutSeconds) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            if (anyPortOpen(port)) {
                return true;
            }
            sleep(500);
        }
        return anyPortOpen(port);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Result run(Path dir, List<String> cmd, long timeoutSeconds) {
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        if (dir != null) {
            pb.directory(dir.toFile());
        }
        try {
            Process p = pb.start();
            StringBuffer out = new StringBuffer();
            // 必须并行读走输出，否则输出超过管道缓冲会让子进程写阻塞、waitFor 假超时
            Thread reader = new Thread(() -> {
                try (var in = p.getInputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (out.length() < 8192) {
                            out.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                        }
                    }
                } catch (IOException ignored) {
                    // 进程被强杀时流会断开，属正常
                }
            }, "bootstrap-run-reader");
            reader.setDaemon(true);
            reader.start();

            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return new Result(-1, "命令超时: " + String.join(" ", cmd));
            }
            reader.join(1000);
            return new Result(p.exitValue(), out.toString());
        } catch (IOException e) {
            return new Result(-2, "无法执行 " + cmd.get(0) + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(-3, "被中断");
        }
    }

    private Process spawn(List<String> cmd, Map<String, String> extraEnv, Path logFile) throws IOException {
        return spawn(cmd, null, extraEnv, logFile);
    }

    private Process spawn(List<String> cmd, Path dir, Map<String, String> extraEnv, Path logFile) throws IOException {
        Files.createDirectories(logFile.getParent());
        ProcessBuilder pb = new ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
        if (dir != null) {
            pb.directory(dir.toFile());
        }
        if (extraEnv != null) {
            pb.environment().putAll(extraEnv);
        }
        return pb.start();
    }

    private Path logFile(String name) {
        Path tools = locate("tools");
        Path root = Files.isDirectory(tools) ? tools.getParent() : Path.of(System.getProperty("user.dir", "."));
        return root.resolve("logs").resolve(name);
    }

    /**
     * 按相对路径定位项目内文件：先看当前工作目录，找不到就沿父目录向上最多 4 层。
     * <p>
     * 兜的是「IDEA 里 working directory 不等于模块根」这种情况——打开父项目时
     * 运行配置的 cwd 可能是上一级，相对路径 `tools/rerank_server.py` 就落空了。
     */
    private Path locate(String relative) {
        Path direct = Path.of(relative).toAbsolutePath().normalize();
        if (Files.exists(direct)) {
            return direct;
        }
        Path dir = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        // 反向兜一种：cwd 恰好是项目父目录（E:\毕业设计），工程在 Demo 子目录
        Path nested = dir.resolve("Demo").resolve(relative).normalize();
        if (Files.exists(nested)) {
            return nested;
        }
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve(relative).normalize();
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        return direct;
    }

    private String httpGet(String url) {
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(3))
                    .build();
            var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                    .timeout(java.time.Duration.ofSeconds(5))
                    .GET()
                    .build();
            var resp = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return resp.statusCode() == 200 ? resp.body() : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private String firstLine(String text) {
        if (text == null || text.isBlank()) {
            return "无输出";
        }
        String trimmed = text.strip();
        int nl = trimmed.indexOf('\n');
        return nl > 0 ? trimmed.substring(0, nl) : trimmed;
    }

    /** 本次启动托管了哪些外部进程（供测试断言用） */
    static int managedCount() {
        return MANAGED.size();
    }
}
