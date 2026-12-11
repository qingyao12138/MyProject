package org.example.demo.service;

import org.example.demo.entity.ChatHistory;

import java.util.List;

/**
 * 查询改写：把用户口语化的提问换成知识库里更可能出现的措辞。
 * <p>
 * 只在首轮检索置信度不足时调用，属于「先检索、后反思、再重检」的轻量 Self-RAG：
 * 正常提问不付任何额外延迟，只有本来就要拒答的那批问题才多花一次小模型调用。
 */
public interface QueryRewriteService {

    /**
     * 生成若干条等价检索语句。
     *
     * @param question   用户原始提问
     * @param priorTurns 同一会话的近期问答，用于把「那要带什么材料」还原成完整问题
     * @return 改写后的检索语句（不含原始问题本身）；未启用、超时或模型无有效输出时返回空列表
     */
    List<String> variants(String question, List<ChatHistory> priorTurns);
}
