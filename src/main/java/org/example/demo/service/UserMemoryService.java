package org.example.demo.service;

import org.example.demo.entity.UserMemory;

import java.util.List;

/**
 * 用户长期记忆。
 * <p>
 * 写入有两条路：用户显式说「记住……」直接落库；普通问答由规则/模型异步抽取，
 * 抽取失败不影响问答本身。
 */
public interface UserMemoryService {

    /**
     * 列出某用户的全部记忆，按命中次数与更新时间倒序
     */
    List<UserMemory> list(Long userId);

    /**
     * 手动新增一条记忆（内容重复时返回已存在的记录）
     */
    UserMemory add(Long userId, String kind, String content, String sourceQuestion);

    /**
     * 删除一条记忆，校验归属，避免越权删他人记忆
     */
    boolean delete(Long userId, Long memoryId);

    /**
     * 清空某用户的全部记忆，返回删除条数
     */
    int clear(Long userId);

    /**
     * 取 topN 记忆用于注入 prompt。会按与当前问题的词面重合度排序，并累加命中次数。
     */
    List<UserMemory> recall(Long userId, String question, int limit);

    /**
     * 一轮问答结束后异步抽取可能值得长期记住的信息
     */
    void rememberFromTurn(Long userId, String question, String answer);
}
