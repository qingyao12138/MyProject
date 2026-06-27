package com.xync.service;

import com.xync.pojo.WaybillComment;

import java.util.List;

public interface WaybillCommentService {
    // 添加评价
    boolean addComment(WaybillComment comment);

    // 根据运单 ID 获取评价
    List<WaybillComment> getCommentsByWaybillId(Integer waybillId);

    // 检查用户是否已评价该运单
    boolean hasUserCommented(Integer userId, Integer waybillId);

    // 获取所有评价（带筛选）
    List<WaybillComment> getAllComments(Integer rating);

    // 新增：获取所有评价（支持星级、搜索、我的评论筛选）
    List<WaybillComment> getAllComments(Integer rating, String keyword, Integer currentUserId, Boolean onlyMy);

    // 回复评价
    boolean replyComment(Integer commentId, String replyContent, Integer replyUserId, String replyUsername);
}