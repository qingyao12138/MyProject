package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.entity.Feedback;
import org.example.demo.service.FeedbackService;
import org.example.demo.vo.FeedbackVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService feedbackService;

    @PostMapping("/submit")
    public Result<Void> submitFeedback(@RequestBody Feedback feedback, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        // 防 mass assignment：直接绑实体时，客户端可以顺手塞进来
        // id（覆盖别人的反馈）、status（自己标「已处理」）、createTime（伪造时间）。
        // 服务端逐个清掉，只留用户真正能写的 question/type
        feedback.setId(null);
        feedback.setUserId(userId);
        feedback.setStatus(0);
        feedback.setCreateTime(null);
        feedbackService.submitFeedback(feedback);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<FeedbackVO>> getFeedbackList(@RequestParam(required = false) Integer status,
                                                    Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        // 管理员看全部，学生只能看到自己提交的反馈
        List<FeedbackVO> list = feedbackService.getFeedbackList(status, admin ? null : userId);
        return Result.success(list);
    }

    @PutMapping("/handle/{id}")
    public Result<Void> handleFeedback(@PathVariable Long id, @RequestParam Integer status) {
        feedbackService.handleFeedback(id, status);
        return Result.success();
    }
}