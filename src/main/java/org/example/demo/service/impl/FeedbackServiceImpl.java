package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.demo.entity.Feedback;
import org.example.demo.entity.User;
import org.example.demo.mapper.FeedbackMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.service.FeedbackService;
import org.example.demo.vo.FeedbackVO;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {

    private final FeedbackMapper feedbackMapper;
    private final UserMapper userMapper;

    @Override
    public void submitFeedback(Feedback feedback) {
        feedback.setStatus(0); // 待处理
        feedbackMapper.insert(feedback);
    }

    @Override
    public List<FeedbackVO> getFeedbackList(Integer status, Long userId) {
        LambdaQueryWrapper<Feedback> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(Feedback::getStatus, status);
        }
        if (userId != null) {
            wrapper.eq(Feedback::getUserId, userId);
        }
        wrapper.orderByDesc(Feedback::getCreateTime);

        List<Feedback> list = feedbackMapper.selectList(wrapper);

        // 查询用户名
        List<Long> userIds = list.stream()
                .map(Feedback::getUserId)
                .distinct()
                .collect(Collectors.toList());

        Map<Long, String> usernameMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            List<User> users = userMapper.selectBatchIds(userIds);
            usernameMap = users.stream()
                    .collect(Collectors.toMap(User::getId, User::getUsername));
        }

        Map<Long, String> finalUsernameMap = usernameMap;
        return list.stream().map(feedback -> {
            FeedbackVO vo = new FeedbackVO();
            vo.setId(feedback.getId());
            vo.setUserId(feedback.getUserId());
            vo.setUsername(finalUsernameMap.getOrDefault(feedback.getUserId(), "未知"));
            vo.setQuestion(feedback.getQuestion());
            vo.setType(feedback.getType());
            vo.setStatus(feedback.getStatus());
            vo.setCreateTime(feedback.getCreateTime());
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public void handleFeedback(Long feedbackId, Integer status) {
        Feedback feedback = feedbackMapper.selectById(feedbackId);
        if (feedback == null) {
            throw new RuntimeException("反馈不存在");
        }
        feedback.setStatus(status);
        feedbackMapper.updateById(feedback);
    }
}