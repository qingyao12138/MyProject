package org.example.demo.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.dto.AnswerFeedbackRequest;
import org.example.demo.dto.PromoteGapRequest;
import org.example.demo.entity.AnswerFeedback;
import org.example.demo.mapper.AnswerFeedbackMapper;
import org.example.demo.service.AnswerFeedbackService;
import org.example.demo.vo.AnswerFeedbackStatsVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 答案级评价：每条 AI 回答下的赞 / 踩。
 *
 * <p>和 {@link FeedbackController}（用户主动提意见）分开：那个是工单，这个是埋点。
 * 埋点接口必须轻——用户点一下就要立刻有反馈，不能在这里跑模型或做重查询。
 */
@RestController
@RequestMapping("/api/feedback/answer")
@RequiredArgsConstructor
public class AnswerFeedbackController {

    private final AnswerFeedbackService answerFeedbackService;
    private final AnswerFeedbackMapper answerFeedbackMapper;

    @PostMapping
    public Result<Void> submit(@RequestBody AnswerFeedbackRequest request, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        answerFeedbackService.submit(userId, request);
        return Result.success();
    }

    /**
     * 批量查当前用户对这些回答的评价。
     *
     * <p>切换会话、刷新页面后要恢复按钮的选中态，否则用户明明踩过，
     * 回来一看又是两个空按钮，会重复提交。
     */
    @GetMapping("/mine")
    public Result<Map<Long, Integer>> mine(@RequestParam List<Long> historyIds, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        Map<Long, Integer> result = new HashMap<>();
        if (historyIds == null || historyIds.isEmpty()) {
            return Result.success(result);
        }
        // 限制批量大小：这个参数来自 URL，不设上限的话一个长列表就能拼出很慢的 in 查询
        List<Long> ids = historyIds.size() > 200 ? historyIds.subList(0, 200) : historyIds;
        answerFeedbackMapper.selectList(new LambdaQueryWrapper<AnswerFeedback>()
                        .eq(AnswerFeedback::getUserId, userId)
                        .in(AnswerFeedback::getHistoryId, ids))
                .forEach(item -> result.put(item.getHistoryId(), item.getRating()));
        return Result.success(result);
    }

    @GetMapping("/stats")
    public Result<AnswerFeedbackStatsVO> stats() {
        return Result.success(answerFeedbackService.stats());
    }

    @GetMapping("/gaps")
    public Result<List<AnswerFeedbackStatsVO.GapStat>> gaps() {
        return Result.success(answerFeedbackService.gaps());
    }

    /**
     * 把一个知识缺口转成待解答单，进入部门答疑流转。
     *
     * <p>返回 true 表示新建成功，false 表示同类问题已在流转中——前端据此提示，
     * 不区分成两种错误码：对管理员来说「已经有了」是正常结果，不是失败。
     */
    @PostMapping("/gaps/promote")
    public Result<Boolean> promoteGap(@RequestBody PromoteGapRequest request, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return Result.success(answerFeedbackService.promoteGap(userId, request.getQuestion(), request.getDepartmentId()));
    }

    @GetMapping("/recent")
    public Result<List<Map<String, Object>>> recent(@RequestParam(defaultValue = "-1") int rating,
                                                    @RequestParam(defaultValue = "50") int limit) {
        return Result.success(answerFeedbackService.recent(rating, limit));
    }
}
