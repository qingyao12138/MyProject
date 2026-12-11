package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.demo.entity.Document;
import org.example.demo.mapper.ChatHistoryMapper;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.service.StatisticsService;
import org.example.demo.vo.HotQuestionVO;
import org.example.demo.vo.StatisticsVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StatisticsServiceImpl implements StatisticsService {

    private final ChatHistoryMapper chatHistoryMapper;
    private final DocumentMapper documentMapper;
    private final UserMapper userMapper;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public StatisticsVO getStatistics() {
        StatisticsVO vo = new StatisticsVO();

        // 总问答数
        vo.setTotalQuestions(chatHistoryMapper.selectCount(null));

        // 总文档数（只算已发布：待审和已下架的文档答不了问题，算进去会让"知识库有多大"虚高）
        vo.setTotalDocuments(documentMapper.selectCount(
                new LambdaQueryWrapper<Document>().eq(Document::getStatus, 1)
        ));

        // 总用户数
        vo.setTotalUsers(userMapper.selectCount(null));

        vo.setTotalSessions(queryLong(
                "SELECT COUNT(DISTINCT session_id) FROM chat_history WHERE session_id IS NOT NULL"));

        vo.setTotalChunks(queryLong("SELECT COUNT(*) FROM document_chunks"));

        vo.setPendingDocuments(queryLong(
                "SELECT COUNT(*) FROM documents WHERE status = 0 AND deleted = 0"));

        vo.setOfflineDocuments(queryLong(
                "SELECT COUNT(*) FROM documents WHERE status = 2 AND deleted = 0"));

        vo.setFeedback(feedback());
        vo.setTrend(trend());
        vo.setSources(sources());

        // 热门问题（取出现次数最多的前10个问题）
        List<HotQuestionVO> hotQuestions = jdbcTemplate.query(
                "SELECT question, COUNT(*) as count FROM chat_history GROUP BY question ORDER BY count DESC LIMIT 10",
                (rs, rowNum) -> {
                    HotQuestionVO hot = new HotQuestionVO();
                    hot.setQuestion(rs.getString("question"));
                    hot.setCount(rs.getLong("count"));
                    return hot;
                }
        );
        vo.setHotQuestions(hotQuestions);

        return vo;
    }

    /**
     * 好评率。rating 只有 1（好评）和 -1（差评）两种取值；
     * 分母为 0 时返回 0 而不是 NaN——前端拿到 NaN 会渲染成 "NaN%"。
     */
    private Map<String, Object> feedback() {
        Map<String, Object> map = new LinkedHashMap<>();
        long good = queryLong("SELECT COUNT(*) FROM answer_feedback WHERE rating = 1");
        long bad = queryLong("SELECT COUNT(*) FROM answer_feedback WHERE rating = -1");
        long total = good + bad;

        map.put("good", good);
        map.put("bad", bad);
        map.put("total", total);
        map.put("goodRate", total == 0 ? 0 : Math.round(good * 1000.0 / total) / 10.0);
        return map;
    }

    /**
     * 近 14 天提问趋势。用 generate_series 补齐没有提问的日期：
     * 只查 chat_history 再按天分组的话，空白的日子会直接缺行，
     * 前端画出来是一条跳着走的折线，看起来像数据丢了。
     */
    private List<Map<String, Object>> trend() {
        return jdbcTemplate.query("""
                SELECT to_char(d.day, 'MM-DD') AS date, COALESCE(c.cnt, 0) AS count
                FROM generate_series(CURRENT_DATE - INTERVAL '13 days', CURRENT_DATE, INTERVAL '1 day') AS d(day)
                LEFT JOIN (
                    SELECT date_trunc('day', create_time) AS day, COUNT(*) AS cnt
                    FROM chat_history
                    WHERE create_time >= CURRENT_DATE - INTERVAL '13 days'
                    GROUP BY 1
                ) c ON c.day = d.day
                ORDER BY d.day
                """, (rs, rowNum) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", rs.getString("date"));
            item.put("count", rs.getLong("count"));
            return item;
        });
    }

    /**
     * 知识库来源分布（只统计未删除的，含待审/下架——这里看的是"资料从哪来"，
     * 不是"有多少能答"，所以不按 status 过滤）
     */
    private List<Map<String, Object>> sources() {
        return jdbcTemplate.query("""
                SELECT COALESCE(NULLIF(source, ''), '未标注') AS source, COUNT(*) AS count
                FROM documents
                WHERE deleted = 0
                GROUP BY 1
                ORDER BY count DESC
                LIMIT 10
                """, (rs, rowNum) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("source", rs.getString("source"));
            item.put("count", rs.getLong("count"));
            return item;
        });
    }

    private long queryLong(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }
}
