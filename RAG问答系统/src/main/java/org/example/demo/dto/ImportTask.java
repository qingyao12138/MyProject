package org.example.demo.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 批量导入任务的进度快照（内存对象，不落库）。
 * <p>
 * 为什么不建表：导入任务是「一次操作」，跑完就没用了，重启丢失也无所谓。
 * 落库反而要清理历史记录、处理僵尸任务，成本高于收益。
 */
@Data
public class ImportTask {

    private String id;

    /** 实际扫描的绝对目录 */
    private String path;

    /** running / done / cancelled / failed */
    private volatile String status = "running";

    private volatile String message = "";

    private volatile int total;

    private volatile int done;

    /** 成功入库 */
    private volatile int ok;

    /** 内容重复被跳过 */
    private volatile int skipped;

    /** 解析失败 / 不支持 / 空文档 */
    private volatile int failed;

    private long startTime = System.currentTimeMillis();

    private volatile long costMs;

    /** 前 20 条失败原因，多了前端也看不完 */
    private List<String> errors = Collections.synchronizedList(new ArrayList<>());

    public synchronized void recordOk() {
        ok++;
        done++;
    }

    public synchronized void recordSkipped() {
        skipped++;
        done++;
    }

    public synchronized void recordFailed() {
        failed++;
        done++;
    }

    public synchronized void addError(String reason) {
        if (errors.size() < 20) {
            errors.add(reason);
        }
    }

    public synchronized void finish(String finalStatus) {
        if ("running".equals(status)) {
            status = finalStatus;
        }
    }
}
