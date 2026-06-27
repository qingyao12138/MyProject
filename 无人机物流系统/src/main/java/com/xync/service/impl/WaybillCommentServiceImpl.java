package com.xync.service.impl;

import com.xync.mapper.WaybillCommentMapper;
import com.xync.mapper.WaybillMapper;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillComment;
import com.xync.service.WaybillCommentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class WaybillCommentServiceImpl implements WaybillCommentService {

    @Autowired
    private WaybillCommentMapper waybillCommentMapper;
    @Autowired
    private WaybillMapper waybillMapper;
    @Override
    public boolean addComment(WaybillComment comment) {
        return waybillCommentMapper.insert(comment) > 0;
    }

    @Override
    public List<WaybillComment> getCommentsByWaybillId(Integer waybillId) {
        return waybillCommentMapper.selectByWaybillId(waybillId);
    }

    @Override
    public boolean hasUserCommented(Integer userId, Integer waybillId) {
        return waybillCommentMapper.selectByUserIdAndWaybillId(userId, waybillId) != null;
    }

    // ... existing code ...
    @Override
    public List<WaybillComment> getAllComments(Integer rating) {
        List<WaybillComment> comments = waybillCommentMapper.getAllComments(rating);

        // 为每条评价添加货物名称
        if (comments != null) {
            for (WaybillComment comment : comments) {
                if (comment.getWaybillId() != null) {
                    Waybill waybill = waybillMapper.findById(comment.getWaybillId());
                    if (waybill != null) {
                        comment.setGoodsName(waybill.getGoodsName());
                    }
                }
            }
        }

        return comments;
    }

    @Override
    public List<WaybillComment> getAllComments(Integer rating, String keyword, Integer currentUserId, Boolean onlyMy) {
        List<WaybillComment> comments = waybillCommentMapper.getAllComments(rating);

        // 为每条评价添加货物名称
        if (comments != null) {
            for (WaybillComment comment : comments) {
                if (comment.getWaybillId() != null) {
                    Waybill waybill = waybillMapper.findById(comment.getWaybillId());
                    if (waybill != null) {
                        comment.setGoodsName(waybill.getGoodsName());
                    }
                }
            }
        }

        // 筛选逻辑
        if (comments != null) {
            comments = comments.stream()
                    .filter(comment -> {
                        // 只看我的评论：检查是否是当前用户的评价或回复
                        if (onlyMy != null && onlyMy && currentUserId != null) {
                            boolean isMyComment = currentUserId.equals(comment.getUserId());
                            boolean isMyReply = comment.getReplyUserId() != null && currentUserId.equals(comment.getReplyUserId());
                            if (!isMyComment && !isMyReply) {
                                return false;
                            }
                        }

                        // 模糊搜索：搜索用户名、评价内容、货物名称、回复内容
                        if (keyword != null && !keyword.trim().isEmpty()) {
                            String searchKeyword = keyword.trim().toLowerCase();
                            boolean matchUsername = comment.getUsername() != null && comment.getUsername().toLowerCase().contains(searchKeyword);
                            boolean matchContent = comment.getContent() != null && comment.getContent().toLowerCase().contains(searchKeyword);
                            boolean matchGoodsName = comment.getGoodsName() != null && comment.getGoodsName().toLowerCase().contains(searchKeyword);
                            boolean matchReplyContent = comment.getReplyContent() != null && comment.getReplyContent().toLowerCase().contains(searchKeyword);
                            boolean matchReplyUsername = comment.getReplyUsername() != null && comment.getReplyUsername().toLowerCase().contains(searchKeyword);

                            return matchUsername || matchContent || matchGoodsName || matchReplyContent || matchReplyUsername;
                        }

                        return true;
                    })
                    .collect(java.util.stream.Collectors.toList());
        }

        return comments;
    }

    @Override
    public boolean replyComment(Integer commentId, String replyContent, Integer replyUserId, String replyUsername) {
        return waybillCommentMapper.reply(commentId, replyContent, replyUserId, replyUsername) > 0;
    }
}