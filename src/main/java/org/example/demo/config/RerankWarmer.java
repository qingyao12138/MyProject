package org.example.demo.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.client.RerankClient;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 启动时预热重排服务。
 * <p>
 * 重排服务首次推理要加载 ONNX 计算图和分配内存，第一句问答会因此多花好几秒。
 * 这里在后台线程先打一次，用户的第一句话就走热路径。
 * 预热失败不影响启动——后续调用会自动降级到特征重排。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RerankWarmer implements ApplicationRunner {

    private final RerankClient rerankClient;

    @Override
    public void run(ApplicationArguments args) {
        CompletableFuture.runAsync(() -> {
            long start = System.currentTimeMillis();
            List<Double> scores = rerankClient.score("预热", List.of("校园卡补办流程"));
            long cost = System.currentTimeMillis() - start;
            if (scores == null) {
                log.warn("重排服务预热失败，问答将使用特征重排（服务恢复后 {} 秒内自动重试）", 30);
            } else {
                log.info("重排服务预热完成，耗时 {}ms", cost);
            }
        });
    }
}
