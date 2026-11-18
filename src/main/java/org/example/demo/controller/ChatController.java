package org.example.demo.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.common.Result;
import org.example.demo.config.RagProperties;
import org.example.demo.dto.ChatRequest;
import org.example.demo.entity.ChatHistory;
import org.example.demo.mapper.ChatHistoryMapper;
import org.example.demo.service.RagService;
import org.example.demo.util.ThinkLevelContext;
import org.example.demo.vo.ChatVO;
import org.example.demo.vo.RetrievalFilter;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private static final long STREAM_TIMEOUT_MS = 300_000L;

    /**
     * 前端「思考」开关允许的取值。空值表示沿用服务端配置
     */
    private static final Set<String> THINK_LEVELS = Set.of("off", "low", "medium", "high");

    private final RagService ragService;
    private final ChatHistoryMapper chatHistoryMapper;
    private final ObjectMapper objectMapper;
    private final RagProperties ragProperties;

    /**
     * 检索模式只对管理员开放。
     * <p>
     * 这是个实验开关（vector / hybrid / position …），普通学生传
     * {@code mode=position} 就能触发 10 万分块的全表扫描（实测 360ms/次），
     * 20 次/分钟即可持续给数据库加压。非管理员一律按默认模式走。
     */
    private static String safeRetrievalMode(String mode, Authentication authentication) {
        if (mode == null || mode.isBlank()) {
            return null;
        }
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (admin) {
            return mode;
        }
        log.warn("非管理员尝试指定检索模式 {}，已忽略", mode);
        return null;
    }

    /**
     * 从请求里组装元数据过滤器；三项全空时返回空过滤器（检索走原路径，零额外开销）
     */
    private static RetrievalFilter filterOf(ChatRequest request) {
        RetrievalFilter filter = new RetrievalFilter();
        filter.setYearFrom(request.getYearFrom());
        filter.setYearTo(request.getYearTo());
        filter.setSource(request.getSource());
        return filter;
    }

    /**
     * 一次性返回（保留给脚本测试与兼容调用）
     */
    @PostMapping("/ask")
    public Result<ChatVO> ask(@Valid @RequestBody ChatRequest request, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        ThinkLevelContext.set(validThinkLevel(request.getThinkLevel()));
        try {
            ChatVO result = ragService.ask(userId, request.getQuestion(), request.getSessionId(),
                    safeRetrievalMode(request.getRetrievalMode(), authentication), filterOf(request));
            // 新答案已经落库，这时才删旧记录：中途失败或停止时不丢原有答案
            deleteReplaced(userId, request.getReplaceHistoryId(), result.getId());
            return Result.success(result);
        } finally {
            ThinkLevelContext.clear();
        }
    }

    /**
     * 流式问答：meta（来源与会话）→ 多个 delta（增量文本）→ done（含记录ID）
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatRequest request, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        AtomicBoolean closed = new AtomicBoolean(false);

        emitter.onCompletion(() -> closed.set(true));
        emitter.onError(e -> closed.set(true));
        emitter.onTimeout(() -> {
            closed.set(true);
            emitter.complete();
        });

        ThinkLevelContext.set(validThinkLevel(request.getThinkLevel()));
        try {
            ragService.askStream(userId, request.getQuestion(), request.getSessionId(),
                    safeRetrievalMode(request.getRetrievalMode(), authentication), filterOf(request),
                    new RagService.StreamListener() {
                    @Override
                    public void onMeta(ChatVO meta) {
                        send(emitter, closed, "meta", meta);
                    }

                    @Override
                    public void onDelta(String text) {
                        send(emitter, closed, "delta", Map.of("text", text));
                    }

                    /**
                     * 思考过程单独走 thinking 事件：前端不认识这个事件就忽略，
                     * 认识的话可以在正文出现前显示「正在思考」，避免十几秒的空白像卡死
                     */
                    @Override
                    public void onThinking(String text) {
                        send(emitter, closed, "thinking", Map.of("text", text));
                    }

                    @Override
                    public void onDone(ChatVO result) {
                        send(emitter, closed, "done", result);
                        closed.set(true);
                        emitter.complete();
                        deleteReplaced(userId, request.getReplaceHistoryId(), result.getId());
                    }

                    @Override
                    public void onError(Throwable error) {
                        log.warn("流式问答失败", error);
                        send(emitter, closed, "error",
                                Map.of("message", error.getMessage() == null ? "生成失败，请稍后重试" : error.getMessage()));
                        closed.set(true);
                        emitter.complete();
                    }

                    /**
                     * 用户点「停止生成」或关掉页面时 closed 会置位：
                     * 服务端据此 dispose 模型流，生成被真正中断（之前只跳过 send，
                     * 模型还在白烧 GPU，半截答案也会照常落库）。
                     */
                    @Override
                    public boolean isCancelled() {
                        return closed.get();
                    }
                });
        } finally {
            // 档位在 askStream 的方法体里已经被读成局部变量，这里清掉只是为了
            // 不让线程池里的下一个请求误继承上一个请求的档位
            ThinkLevelContext.clear();
        }

        return emitter;
    }

    /**
     * 思考档位白名单。
     * <p>
     * 必须校验，不能直接透传：这个值最终会进 Ollama 请求体的 {@code think} 字段，
     * 让用户可控的字符串原样落到上游是个不该开的口子。非法值和空值一律当作"没指定"，
     * 回落到 {@code rag.model.think-level}。
     */
    private static String validThinkLevel(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase();
        return THINK_LEVELS.contains(value) ? value : null;
    }

    /**
     * 当前生效的对话模型与思考档位，给顶栏那个模型标识用。
     * <p>
     * 不走 {@code /api/health}：那个接口会真的去探 Ollama（每次 30ms 左右），
     * 而这里只是展示"现在是谁在回答"，读配置和网关状态就够，不需要探活。
     */
    @GetMapping("/model-info")
    public Result<Map<String, Object>> modelInfo() {
        RagProperties.Model config = ragProperties.getModel();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("localFirst", config.isLocalFirst());
        data.put("chatModel", config.isLocalFirst() ? config.getFallbackModel() : "云端模型");
        data.put("thinkLevel", config.isThink() ? config.getThinkLevel() : "off");
        return Result.success(data);
    }

    @GetMapping("/history")
    public Result<List<ChatHistory>> getHistory(
            Authentication authentication,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String keyword) {
        Long userId = (Long) authentication.getPrincipal();

        LambdaQueryWrapper<ChatHistory> wrapper = new LambdaQueryWrapper<ChatHistory>()
                .eq(ChatHistory::getUserId, userId)
                .orderByDesc(ChatHistory::getCreateTime)
                .orderByDesc(ChatHistory::getId);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            // 只搜问题与自定标题，不搜答案正文：答案动辄上千字，ILIKE 扫全表还容易
            // 因为某个泛词命中一堆不相干记录，搜索的意义反而变差
            wrapper.and(w -> w.like(ChatHistory::getQuestion, kw)
                    .or()
                    .like(ChatHistory::getSessionTitle, kw));
        }

        // size 直接来自请求参数，不设上限的话 size=100000 就能拉爆内存
        Page<ChatHistory> pageParam = new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size)));
        List<ChatHistory> history = chatHistoryMapper.selectPage(pageParam, wrapper).getRecords();

        return Result.success(history);
    }

    /**
     * 取某个会话的全部轮次，用于侧栏点回历史对话
     */
    @GetMapping("/session/{sessionId}")
    public Result<List<ChatHistory>> getSession(@PathVariable String sessionId, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        List<ChatHistory> records = chatHistoryMapper.selectList(
                new LambdaQueryWrapper<ChatHistory>()
                        .eq(ChatHistory::getUserId, userId)
                        .eq(ChatHistory::getSessionId, sessionId)
                        .orderByAsc(ChatHistory::getCreateTime)
                        .orderByAsc(ChatHistory::getId)
        );
        return Result.success(records);
    }

    /**
     * 重命名会话。
     * <p>
     * 标题写在该会话的每一轮记录上（会话没有独立的表），前端优先显示它，
     * 为空才回落显示问题原文。改名只影响展示，不改任何一轮的问题与回答。
     */
    @PutMapping("/session/{sessionId}/title")
    public Result<Integer> renameSession(@PathVariable String sessionId,
                                         @RequestBody Map<String, String> body,
                                         Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        String title = body == null ? null : body.get("title");
        if (title == null || title.isBlank()) {
            return Result.error(400, "标题不能为空");
        }
        String trimmed = title.trim();
        if (trimmed.length() > 60) {
            // 侧栏一行放不下，超过 60 字必然被截断，不如在这里就拦住
            return Result.error(400, "标题最多 60 个字");
        }
        int updated = chatHistoryMapper.update(null,
                new LambdaUpdateWrapper<ChatHistory>()
                        .eq(ChatHistory::getUserId, userId)
                        .eq(ChatHistory::getSessionId, sessionId)
                        .set(ChatHistory::getSessionTitle, trimmed));
        if (updated == 0) {
            return Result.error(404, "会话不存在");
        }
        return Result.success(updated);
    }

    /**
     * 删除会话（连同它的全部轮次）。
     * <p>
     * answer_feedback 对 chat_history 是 ON DELETE CASCADE，评价记录跟着一起删——
     * 这是有意的：孤立的评价没有分析价值，还会让看板的分母对不上。
     */
    @DeleteMapping("/session/{sessionId}")
    public Result<Integer> deleteSession(@PathVariable String sessionId, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        int deleted = chatHistoryMapper.delete(
                new LambdaQueryWrapper<ChatHistory>()
                        .eq(ChatHistory::getUserId, userId)
                        .eq(ChatHistory::getSessionId, sessionId));
        if (deleted == 0) {
            return Result.error(404, "会话不存在");
        }
        log.info("用户 {} 删除会话 {}，共 {} 轮", userId, sessionId, deleted);
        return Result.success(deleted);
    }

    /**
     * 重新生成 / 修改问题重问后的旧记录清理。
     * <p>
     * 三个安全点：只删自己的记录；新记录已经落库才执行；新旧 ID 相同就跳过
     * （正常流程不会相同，但传参出错时不能让用户把自己刚生成的答案删掉）。
     */
    private void deleteReplaced(Long userId, Long replaceHistoryId, Long newId) {
        if (replaceHistoryId == null || replaceHistoryId.equals(newId)) {
            return;
        }
        try {
            int deleted = chatHistoryMapper.delete(new LambdaQueryWrapper<ChatHistory>()
                    .eq(ChatHistory::getId, replaceHistoryId)
                    .eq(ChatHistory::getUserId, userId));
            if (deleted > 0) {
                log.info("用户 {} 以新记录 {} 替换旧记录 {}", userId, newId, replaceHistoryId);
            }
        } catch (Exception e) {
            // 清理失败不影响本次问答结果，只会在历史里多留一条旧记录
            log.warn("旧记录 {} 清理失败：{}", replaceHistoryId, e.getMessage());
        }
    }

    private void send(SseEmitter emitter, AtomicBoolean closed, String event, Object payload) {        if (closed.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(objectMapper.writeValueAsString(payload), MediaType.TEXT_PLAIN));
        } catch (IOException | IllegalStateException e) {
            // 客户端已断开，停止后续推送
            closed.set(true);
        }
    }
}
