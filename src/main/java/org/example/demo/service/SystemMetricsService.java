package org.example.demo.service;

import java.util.Map;

public interface SystemMetricsService {

    /**
     * 运行时快照：JVM 内存/CPU/线程、接口请求量与耗时、缓存命中率。
     * 依赖健康状态不在这个接口里——它由 /api/health 负责，前端两者组合展示。
     */
    Map<String, Object> snapshot();
}
