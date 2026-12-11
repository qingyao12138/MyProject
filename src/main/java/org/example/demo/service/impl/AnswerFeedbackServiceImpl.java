package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.dto.AnswerFeedbackRequest;
import org.example.demo.entity.AnswerFeedback;
import org.example.demo.entity.ChatHistory;
import org.example.demo.entity.PendingQuestion;
import org.example.demo.mapper.AnswerFeedbackMapper;
import org.example.demo.mapper.ChatHistoryMapper;
import org.example.demo.mapper.PendingQuestionMapper;
import org.example.demo.service.AnswerFeedbackService;
import org.example.demo.vo.AnswerFeedbackStatsVO;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnswerFeedbackServiceImpl implements AnswerFeedbackService {

    /** 差评原因白名单。前端加了新选项而这里没同步的话，用户会看到"提交成功"但库里是 null */
    private static final Set<String> REASONS = Set.of(
            "答非所问", "资料缺失", "内容有误", "引用不准", "回答太慢", "其他");

    private static final Set<String> THINK_LEVELS = Set.of("off", "low", "medium", "high");

    private final AnswerFeedbackMapper answerFeedbackMapper;
    private final ChatHistoryMapper chatHistoryMapper;
    private final PendingQuestionMapper pendingMapper;

    @Override
    public void submit(Long userId, AnswerFeedbackRequest request) {
        if (request.getHistoryId() == null) {
            throw new IllegalArgumentException("缺少回答标识，无法评价");
        }
        Integer rating = request.getRating();
        if (rating == null || (rating != 1 && rating != -1)) {
            throw new IllegalArgumentException("评价只能是好评或差评");
        }

        // 回查这条回答：既校验归属（不能给别人的回答打分），也顺手拿到问题原文，
        // 不依赖前端传什么就存什么
        ChatHistory history = chatHistoryMapper.selectById(request.getHistoryId());
        if (history == null) {
            throw new IllegalArgumentException("这条回答已不存在，无法评价");
        }
        if (!userId.equals(history.getUserId())) {
            throw new IllegalArgumentException("只能评价自己的回答");
        }

        String reason = null;
        if (rating == -1) {
            reason = request.getReason();
            if (reason == null || !REASONS.contains(reason)) {
                // 原因选填更友好，但存进去的必须是白名单里的值，否则统计里出现一堆拼写变体
                reason = reason == null || reason.isBlank() ? "未注明" : "其他";
            }
        }

        String thinkLevel = request.getThinkLevel();
        if (thinkLevel != null) {
            thinkLevel = thinkLevel.trim().toLowerCase();
            if (!THINK_LEVELS.contains(thinkLevel)) {
                thinkLevel = null;
            }
        }

        String comment = request.getComment();
        if (comment != null) {
            comment = comment.trim();
            if (comment.length() > 500) {
                comment = comment.substring(0, 500);
            }
            if (comment.isEmpty()) {
                comment = null;
            }
        }

        // 同一个人对同一条回答只留一个评价：改主意就覆盖。
        // 用"查了再更新"而不是 ON CONFLICT，因为要兼容 MyBatis-Plus 的实体字段填充
        AnswerFeedback existing = answerFeedbackMapper.selectOne(new LambdaQueryWrapper<AnswerFeedback>()
                .eq(AnswerFeedback::getHistoryId, request.getHistoryId())
                .eq(AnswerFeedback::getUserId, userId));

        AnswerFeedback record = existing == null ? new AnswerFeedback() : existing;
        record.setHistoryId(request.getHistoryId());
        record.setUserId(userId);
        record.setRating(rating);
        record.setReason(reason);
        record.setComment(comment);
        record.setQuestion(truncate(history.getQuestion(), 500));
        record.setThinkLevel(thinkLevel);
        record.setCached(Boolean.TRUE.equals(request.getCached()));
        record.setUpdateTime(LocalDateTime.now());

        if (existing == null) {
            answerFeedbackMapper.insert(record);
        } else {
            answerFeedbackMapper.updateById(record);
        }

        log.info("答案评价：user={} history={} rating={} reason={} think={}",
                userId, request.getHistoryId(), rating, reason, thinkLevel);
    }

    @Override
    public AnswerFeedbackStatsVO stats() {
        AnswerFeedbackStatsVO vo = new AnswerFeedbackStatsVO();

        Map<String, Object> overall = answerFeedbackMapper.overall();
        long total = toLong(overall.get("total"));
        long good = toLong(overall.get("good"));
        long bad = toLong(overall.get("bad"));
        vo.setTotal(total);
        vo.setGood(good);
        vo.setBad(bad);
        vo.setSatisfaction(percent(good, total));

        vo.setByThinkLevel(answerFeedbackMapper.byThinkLevel().stream().map(row -> {
            AnswerFeedbackStatsVO.LevelStat stat = new AnswerFeedbackStatsVO.LevelStat();
            stat.setLevel(String.valueOf(row.get("level")));
            stat.setTotal(toLong(row.get("total")));
            stat.setGood(toLong(row.get("good")));
            stat.setBad(toLong(row.get("bad")));
            stat.setSatisfaction(percent(stat.getGood(), stat.getTotal()));
            return stat;
        }).toList());

        vo.setByReason(answerFeedbackMapper.byReason().stream().map(row -> {
            AnswerFeedbackStatsVO.ReasonStat stat = new AnswerFeedbackStatsVO.ReasonStat();
            stat.setReason(String.valueOf(row.get("reason")));
            stat.setTotal(toLong(row.get("total")));
            return stat;
        }).toList());

        vo.setTrend(answerFeedbackMapper.dailyTrend().stream().map(row -> {
            AnswerFeedbackStatsVO.TrendStat stat = new AnswerFeedbackStatsVO.TrendStat();
            stat.setDay(String.valueOf(row.get("day")));
            stat.setGood(toLong(row.get("good")));
            stat.setBad(toLong(row.get("bad")));
            return stat;
        }).toList());

        return vo;
    }

    @Override
    public List<AnswerFeedbackStatsVO.GapStat> gaps() {
        return answerFeedbackMapper.gaps().stream().map(row -> {
            AnswerFeedbackStatsVO.GapStat stat = new AnswerFeedbackStatsVO.GapStat();
            stat.setQuestion((String) row.get("question"));
            stat.setTotal(toLong(row.get("total")));
            stat.setReasons((String) row.get("reasons"));
            stat.setComments((String) row.get("comments"));
            stat.setLastTime(toLocalDateTime(row.get("last_time")));
            stat.setPendingId(toLongOrNull(row.get("pending_id")));
            stat.setPendingStatus(toIntOrNull(row.get("pending_status")));
            return stat;
        }).toList();
    }

    @Override
    public boolean promoteGap(Long operatorId, String question, Long departmentId) {
        String text = question == null ? "" : question.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("缺口问题为空，无法转待办");
        }
        if (text.length() > 500) {
            text = text.substring(0, 500);
        }
        // 幂等：同一类问题已在流转中（待解答）或已补录（已解答）就不要再建单。
        // 用去标点文本比对，避免「宿舍几点熄灯」和「宿舍几点熄灯？」各转一次
        if (answerFeedbackMapper.countActivePending(text) > 0) {
            return false;
        }

        // 借用该缺口最近一条差评的提问人/会话，待解答列表里就能显示真实学生名
        Map<String, Object> latest = answerFeedbackMapper.findLatestBadFeedback(text);
        Long sourceUserId = latest == null ? null : toLongOrNull(latest.get("user_id"));
        Long historyId = latest == null ? null : toLongOrNull(latest.get("history_id"));
        String sessionId = latest == null ? null : (String) latest.get("session_id");

        PendingQuestion pending = new PendingQuestion();
        // 找不到原始提问人时退化为操作者自己：user_id 可空但列表里显示「—」不好看
        pending.setUserId(sourceUserId != null ? sourceUserId : operatorId);
        pending.setSessionId(sessionId);
        pending.setHistoryId(historyId);
        pending.setQuestion(text);
        pending.setChosenDepartmentId(departmentId);
        pending.setStatus(0);
        pendingMapper.insert(pending);

        log.info("知识缺口转待办：缺口={}，待办id={}，部门={}，操作人={}",
                text, pending.getId(), departmentId, operatorId);
        return true;
    }

    @Override
    public List<Map<String, Object>> recent(int rating, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return answerFeedbackMapper.recentByRating(rating, safeLimit);
    }

    /** JDBC 的 count 回来可能是 Long / BigInteger，统一收口，避免 ClassCastException */
    private long toLong(Object value) {
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }

    private Double percent(long part, long total) {
        if (total <= 0) {
            return null;
        }
        return Math.round(part * 1000.0 / total) / 10.0;
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        return null;
    }

    /** 可空列的 count/id：null 保持 null，前端据此区分「未转」和「已转」 */
    private Long toLongOrNull(Object value) {
        return value == null ? null : toLong(value);
    }

    private Integer toIntOrNull(Object value) {
        return value == null ? null : Integer.valueOf(value.toString());
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
