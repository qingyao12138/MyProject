package org.example.demo.enums;

/**
 * 用户问题的意图类型。
 * <p>
 * 分流的目的不是"分类准确率好看"，而是让不同的问题走不同的处理链路：
 * 寒暄不需要检索，办事诉求可以直接给结构化导航，只有真正的知识问题才进 RAG。
 */
public enum IntentType {

    /**
     * 寒暄、致谢、询问系统能力，直接回复不检索
     */
    CHITCHAT,

    /**
     * 办事诉求，命中办事导航条目，返回结构化步骤
     */
    NAVIGATION,

    /**
     * 知识问答，走 RAG 检索 + 大模型生成
     */
    KNOWLEDGE
}
