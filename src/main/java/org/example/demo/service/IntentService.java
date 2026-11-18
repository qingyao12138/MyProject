package org.example.demo.service;

import org.example.demo.vo.IntentRoute;

public interface IntentService {

    /**
     * 判定问题意图，决定后续走闲聊回复、办事导航还是 RAG 检索
     */
    IntentRoute route(String question);
}
