package org.example.demo.service;

import org.example.demo.entity.Feedback;
import org.example.demo.vo.FeedbackVO;

import java.util.List;

public interface FeedbackService {

    /**
     * 提交反馈
     */
    void submitFeedback(Feedback feedback);

    /**
     * 获取反馈列表
     *
     * @param status 处理状态筛选，可为空
     * @param userId 为空表示管理员查询全部，非空表示只查该用户
     */
    List<FeedbackVO> getFeedbackList(Integer status, Long userId);

    /**
     * 处理反馈
     */
    void handleFeedback(Long feedbackId, Integer status);
}