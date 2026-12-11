package org.example.demo.service;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.util.Map;

/**
 * 对话模型的统一入口：云端优先，云端不可用时自动切本地。
 * <p>
 * 为什么不直接注入 {@code ChatModel}：Spring AI 的自动配置只会建一个 {@code ChatModel}
 * （由 {@code spring.ai.model.chat} 决定是 openai 还是 ollama），两个供应商不能同时生效。
 * 所以这里自己拿云端模型做主力、自己 new 一个 Ollama 模型做备胎，把"选谁"这件事收到一处，
 * 业务代码只认这个接口。
 * <p>
 * 为什么需要兜底：云端按量计费/有配额，配额打满时返回的是 <b>HTTP 429 而不是网络错误</b>，
 * Spring AI 会重试两次后抛出 —— 用户看到的是"系统内部错误"，整条问答链路直接不可用。
 * 2026-11-16 就真实发生过一次：火山方舟的"安全体验模式"额度用尽，全部问答 400/500。
 * 检索、向量化、重排都在本地，只有生成这一环依赖外部，兜底成本最低、收益最大。
 */
public interface ModelGateway {

    /**
     * 同步生成
     *
     * @param tag 调用方标识，只用于日志（失败时能看出是"回答"还是"摘要"挂了）
     */
    String call(Prompt prompt, String tag);

    /**
     * 同步生成，指定本轮的思考档位（{@code off}/{@code low}/{@code medium}/{@code high}）。
     * <p>
     * 档位只对本地模型有意义——云端走 {@code reasoning-effort} 配置，这里传什么都没用。
     * {@code null} 或空串表示沿用 {@code rag.model.think-level}。
     */
    default String call(Prompt prompt, String tag, String thinkLevel) {
        return call(prompt, tag);
    }

    /**
     * 辅助型同步生成：HyDE、查询改写、记忆抽取、文档摘要这类"补料"调用。
     * <p>
     * 与 {@link #call} 的唯一区别是<b>本地模型下不打开思考</b>。原因是本地优先后所有调用
     * 都挤在同一个 9B 上：思考一次要 20~30 秒，而这些调用各自只有 6 秒级的超时预算，
     * 打开思考等于必然失败；它们还占着 ollama 的推理槽，把主回答一起拖到超时。
     * <p>
     * 云端模式下两者没有差别（云端走 reasoning-effort 配置）。
     */
    default String callFast(Prompt prompt, String tag) {
        return call(prompt, tag);
    }

    /**
     * 流式生成。云端在吐出第一个字之前失败，整段改用本地；已经在吐字之后失败，保留已输出内容
     * （半截答案也比"报错清屏"有用）
     */
    Flux<ChatResponse> stream(Prompt prompt, String tag);

    /**
     * 流式生成，指定本轮的思考档位。语义同 {@link #call(Prompt, String, String)}
     */
    default Flux<ChatResponse> stream(Prompt prompt, String tag, String thinkLevel) {
        return stream(prompt, tag);
    }

    /**
     * 当前是否处于兜底状态（云端连续失败后熔断中）
     */
    boolean degraded();

    /**
     * 供自检接口展示的运行时状态
     */
    Map<String, Object> stats();
}
