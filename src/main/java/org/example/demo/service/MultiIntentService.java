package org.example.demo.service;

import java.util.List;

/**
 * 多意图拆解：把「一句话问了好几件事」拆成若干独立子问题。
 * <p>
 * 和查询改写（{@link QueryRewriteService}）的区别：改写是「同一个问题的不同说法」，
 * 拆解是「不同的问题」。前者为了召回得更全，后者为了答得更全——不拆的话模型只会答一半。
 * <p>
 * 属于「先判断、再检索」的前置步骤，正常情况下一次小模型调用（3 秒超时），
 * 判断为单意图时不改任何行为。
 */
public interface MultiIntentService {

    /**
     * 判断并拆解。
     *
     * @param question 用户原始提问
     * @return 子问题列表；单意图、未启用、超时或模型输出不可用时返回空列表（调用方按单意图处理）
     */
    List<String> split(String question);
}
