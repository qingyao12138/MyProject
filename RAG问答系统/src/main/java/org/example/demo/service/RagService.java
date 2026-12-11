package org.example.demo.service;

import org.example.demo.vo.ChatVO;
import org.example.demo.vo.RetrievalFilter;

public interface RagService {

    /**
     * RAG 问答（一次性返回）
     *
     * @param sessionId 会话标识，首轮传 null
     */
    default ChatVO ask(Long userId, String question, String sessionId) {
        return ask(userId, question, sessionId, null);
    }

    /**
     * RAG 问答（一次性返回），可指定检索模式
     *
     * @param mode vector / hybrid，传 null 取配置文件中的设置
     */
    default ChatVO ask(Long userId, String question, String sessionId, String mode) {
        return ask(userId, question, sessionId, mode, null);
    }

    /**
     * RAG 问答（一次性返回），可指定检索模式与元数据过滤
     *
     * @param filter 年份/来源过滤，null 表示不过滤
     */
    ChatVO ask(Long userId, String question, String sessionId, String mode, RetrievalFilter filter);

    /**
     * RAG 问答（流式返回）
     *
     * @param sessionId 会话标识，首轮传 null
     * @param listener  流式回调：先 onMeta 再多次 onDelta，最后 onDone
     */
    default void askStream(Long userId, String question, String sessionId, StreamListener listener) {
        askStream(userId, question, sessionId, null, listener);
    }

    /**
     * RAG 问答（流式返回），可指定检索模式
     */
    default void askStream(Long userId, String question, String sessionId, String mode, StreamListener listener) {
        askStream(userId, question, sessionId, mode, null, listener);
    }

    /**
     * RAG 问答（流式返回），可指定检索模式与元数据过滤
     */
    void askStream(Long userId, String question, String sessionId, String mode,
                   RetrievalFilter filter, StreamListener listener);

    /**
     * 流式问答回调
     */
    interface StreamListener {

        /**
         * 检索完成，先告知来源与会话标识，前端可立即展示引用
         */
        void onMeta(ChatVO meta);

        /**
         * 增量文本
         */
        void onDelta(String text);

        /**
         * 思考过程的增量（仅本地模型开着 {@code rag.model.think} 时会有）。
         * <p>
         * 与 {@link #onDelta} 严格分开：思考内容不进答案、不进缓存、不落库，
         * 只用来让界面在正文出现前有东西可显示。默认什么都不做，
         * 不关心思考过程的实现（比如同步问答）可以不覆盖它。
         */
        default void onThinking(String text) {
        }

        /**
         * 生成结束并已落库
         */
        void onDone(ChatVO result);

        /**
         * 异常
         */
        void onError(Throwable error);

        /**
         * 调用方是否已取消（用户点了「停止生成」或断开了 SSE）。
         * <p>
         * 之前这个信号只让 {@code send()} 静默跳过，模型流订阅没人取消——
         * 9B 模型把答案生成完、半截答案照样落库、还触发记忆抽取，
         * GPU 白烧几十秒且用户每分钟能挂 20 个生成任务在队列上。
         * 实现方返回 true 后，流会在下一个增量到达时被 dispose，
         * 生成被中断、不落库、不进缓存、不抽记忆。
         */
        default boolean isCancelled() {
            return false;
        }

        /**
         * 注册「立即取消」回调：超时或连接断开时由调用方直接触发，不必等下一个增量。
         * <p>
         * {@link #isCancelled()} 只在模型吐字时才有机会被检查；如果请求还排在
         * Ollama 队列里、或模型正在处理长 prompt（首字前 1~3 秒），这段时间取消信号
         * 是收不到的，GPU 会继续为已经没人要的答案干活。注册回调后，超时可以当刻取消。
         * <p>
         * 默认空实现，不影响同步问答等不关心取消的场景。
         */
        default void registerCancelHandler(Runnable handler) {
        }
    }
}
