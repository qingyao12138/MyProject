package org.example.demo.service;

import org.example.demo.entity.ChatHistory;

import java.util.List;

/**
 * HyDE（Hypothetical Document Embeddings）：假设答案检索。
 * <p>
 * 学生的提问和文档的写法之间隔着一道语体转换：「饭卡消磁了咋整」与「校园卡因受磁场影响
 * 无法读取时的处理流程」说的是同一件事，但一个是疑问句、一个是陈述句，
 * bge-m3 把两者编到向量空间里并不相邻。HyDE 让模型先写一段"资料里大概会怎么写这段答案"，
 * 再用这段文字的向量去检索——问句被提前翻译成文档语体，两者落进同一个邻域。
 * <p>
 * 与查询改写的分工：改写解决"用词不同"（同义词、简称、口语），HyDE 解决"句式和抽象层级不同"。
 * 两者都在首轮低置信时触发，互相补充而不是替代。
 * <p>
 * 注意：假设答案只用于检索，绝不会进入回答上下文——它是模型编的，写进 prompt 就等于让模型抄自己。
 */
public interface HydeService {

    /**
     * 生成一段「假设文档里会出现的答案」。
     *
     * @param question   用户原始提问
     * @param priorTurns 同一会话的近期问答，用于补全指代
     * @return 假设答案文本；未启用、超时、模型无有效输出时返回 null
     */
    String hypothetical(String question, List<ChatHistory> priorTurns);
}
