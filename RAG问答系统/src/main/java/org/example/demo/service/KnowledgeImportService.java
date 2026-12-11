package org.example.demo.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.dto.ImportTask;
import org.example.demo.util.ByteArrayMultipartFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 从服务器目录批量导入知识库（前端「批量导入」入口）。
 * <p>
 * 为什么要有它：以前把语料库导进系统只能跑后端脚本，界面里只能一个一个传文件。
 * 语料库有上万篇 md，手工点不现实；这个服务把「选目录 → 逐篇入库 → 看进度」
 * 搬到页面上，走的是和单文件上传完全相同的一条链路（解析、哈希去重、切块、
 * 倒排索引），不另写一套。
 * <p>
 * 三个刻意的约束：
 * <ul>
 *   <li><b>路径白名单</b>：只允许导入 {@code rag.import.allowed-root} 下的目录，
 *       否则这个接口等于给管理员开了任意读盘的口子；</li>
 *   <li><b>单线程执行</b>：导入本身是 IO + 解析密集操作，并发跑只会把数据库和
 *       向量服务一起拖垮，排队反而更快也更好观察；</li>
 *   <li><b>单次上限</b>：默认 5000 个文件，超了要求分批——避免一次误操作把
 *       两万篇语料全塞进去，中途想停都停不下来。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeImportService {

    private static final Set<String> ALLOWED = Set.of(
            "pdf", "doc", "docx", "txt", "md", "xls", "xlsx", "csv", "ppt", "pptx", "json");

    private final KnowledgeService knowledgeService;

    /** 只允许导入这个目录下的文件；对应 docker-compose 里挂进来的语料库 */
    @Value("${rag.import.allowed-root:/import/corpus}")
    private String allowedRoot;

    @Value("${rag.import.max-files:5000}")
    private int maxFiles;

    private final Map<String, ImportTask> tasks = new ConcurrentHashMap<>();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "knowledge-import");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * 扫描目录并开始异步导入。
     *
     * @param rawPath     服务器上的目录（必须在白名单根目录下）
     * @param autoApprove true 时导入即发布，适合已清洗过的语料
     */
    public ImportTask start(String rawPath, boolean autoApprove, Long userId) {
        Path target = resolveInsideRoot(rawPath);
        List<Path> files = collect(target);

        ImportTask task = new ImportTask();
        task.setId(UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        task.setPath(target.toString());
        task.setTotal(files.size());
        task.setMessage("已开始导入 " + files.size() + " 个文件");
        tasks.put(task.getId(), task);

        log.info("批量导入开始：目录 {}，{} 个文件，自动发布={}，任务 {}",
                target, files.size(), autoApprove, task.getId());
        executor.submit(() -> run(task, files, autoApprove, userId));
        return task;
    }

    public ImportTask get(String id) {
        ImportTask task = tasks.get(id);
        if (task == null) {
            throw new IllegalArgumentException("导入任务不存在或已过期");
        }
        return task;
    }

    public void cancel(String id) {
        ImportTask task = tasks.get(id);
        if (task != null && "running".equals(task.getStatus())) {
            task.setStatus("cancelled");
            task.setMessage("已请求停止，正在结束当前文件");
        }
    }

    // ------------------------------------------------------------------ 执行

    private void run(ImportTask task, List<Path> files, boolean autoApprove, Long userId) {
        long begin = System.currentTimeMillis();
        try {
            for (Path file : files) {
                if ("cancelled".equals(task.getStatus())) {
                    break;
                }
                try {
                    knowledgeService.uploadDocument(
                            ByteArrayMultipartFile.of(file), userId, "批量导入", autoApprove);
                    task.recordOk();
                } catch (IllegalArgumentException e) {
                    String msg = e.getMessage() == null ? "" : e.getMessage();
                    if (msg.contains("已存在")) {
                        task.recordSkipped();
                    } else {
                        task.recordFailed();
                        task.addError(file.getFileName() + "：" + msg);
                    }
                } catch (Exception e) {
                    task.recordFailed();
                    task.addError(file.getFileName() + "：" + e.getClass().getSimpleName()
                            + (e.getMessage() == null ? "" : " " + e.getMessage()));
                }
                if (task.getDone() % 100 == 0) {
                    log.info("批量导入进度：{}/{}", task.getDone(), task.getTotal());
                }
            }
            task.finish("cancelled".equals(task.getStatus()) ? "cancelled" : "done");
            task.setMessage(String.format("导入结束：成功 %d，重复跳过 %d，失败 %d",
                    task.getOk(), task.getSkipped(), task.getFailed()));
            log.info("批量导入完成，任务 {}：{}", task.getId(), task.getMessage());
        } catch (Exception e) {
            log.error("批量导入异常终止，任务 {}", task.getId(), e);
            task.finish("failed");
            task.setMessage("导入中断：" + e.getMessage());
        } finally {
            task.setCostMs(System.currentTimeMillis() - begin);
        }
    }

    // ------------------------------------------------------------------ 路径与文件

    /**
     * 列出白名单根目录下（或指定子目录下）的一级子目录，供前端「选择目录」用。
     * 只返回目录、不返回文件：导入是按目录递归扫的，文件不该出现在选择器里。
     */
    public List<Map<String, Object>> listDirs(String rawPath) {
        Path root = Paths.get(allowedRoot).toAbsolutePath().normalize();
        Path target = (rawPath == null || rawPath.isBlank()) ? root : resolveInsideRoot(rawPath);
        try (Stream<Path> stream = Files.list(target)) {
            return stream
                    .filter(Files::isDirectory)
                    .filter(p -> !p.getFileName().toString().startsWith("."))
                    .sorted()
                    .map(p -> {
                        Map<String, Object> node = new LinkedHashMap<>();
                        node.put("name", p.getFileName().toString());
                        node.put("path", p.toString());
                        node.put("hasChildren", hasSubDir(p));
                        return node;
                    })
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new IllegalArgumentException("读取目录失败：" + e.getMessage());
        }
    }

    private static boolean hasSubDir(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.anyMatch(Files::isDirectory);
        } catch (IOException e) {
            return false;
        }
    }

    private Path resolveInsideRoot(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalArgumentException("请填写要导入的服务器目录");
        }
        Path root = Paths.get(allowedRoot).toAbsolutePath().normalize();
        Path target = Paths.get(rawPath.trim()).toAbsolutePath().normalize();
        // Windows 路径大小写不敏感，统一转小写比较，避免 E:\ 与 e:\ 判成不同根
        if (!target.toString().toLowerCase(Locale.ROOT)
                .startsWith(root.toString().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("只能导入以下目录内的文件：" + root);
        }
        if (!Files.isDirectory(target)) {
            throw new IllegalArgumentException("目录不存在：" + target);
        }
        return target;
    }

    private List<Path> collect(Path dir) {
        try (Stream<Path> stream = Files.walk(dir)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString();
                        // 跳过隐藏文件与 Office 临时文件
                        return !name.startsWith(".") && !name.startsWith("~$");
                    })
                    .filter(p -> ALLOWED.contains(extensionOf(p)))
                    .sorted()
                    .collect(Collectors.toList());
            if (files.isEmpty()) {
                throw new IllegalArgumentException("该目录下没有可导入的文件（支持 "
                        + String.join(" / ", ALLOWED.stream().sorted().toList()) + "）");
            }
            if (files.size() > maxFiles) {
                throw new IllegalArgumentException("单次最多导入 " + maxFiles + " 个文件，当前目录有 "
                        + files.size() + " 个，请选择更小的目录分批导入");
            }
            return files;
        } catch (IOException e) {
            throw new IllegalArgumentException("读取目录失败：" + e.getMessage());
        }
    }

    private static String extensionOf(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
