package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.AnswerFeedback;

import java.util.List;
import java.util.Map;

/**
 * 答案评价。
 *
 * <p>聚合查询直接写 SQL 而不在 Java 里遍历：评价量会随问答次数线性增长，
 * 全量拉回来再 count 迟早会拖慢看板。分组交给数据库，一次查询解决。
 */
@Mapper
public interface AnswerFeedbackMapper extends BaseMapper<AnswerFeedback> {

    /** 总体：好评数、差评数、总数，一次查询取齐 */
    @Select("""
            SELECT
                COUNT(*)                                        AS total,
                COUNT(*) FILTER (WHERE rating = 1)              AS good,
                COUNT(*) FILTER (WHERE rating = -1)             AS bad
            FROM answer_feedback
            """)
    Map<String, Object> overall();

    /**
     * 分思考档位的满意度。
     *
     * <p>这是答辩时最有说服力的一张表：低档位好评率是不是真的比关档高，
     * 高出来的那部分值不值得多等一分钟，用数据说话而不是靠感觉。
     */
    @Select("""
            SELECT
                COALESCE(think_level, 'unknown')                AS level,
                COUNT(*)                                        AS total,
                COUNT(*) FILTER (WHERE rating = 1)              AS good,
                COUNT(*) FILTER (WHERE rating = -1)             AS bad
            FROM answer_feedback
            GROUP BY COALESCE(think_level, 'unknown')
            ORDER BY total DESC
            """)
    List<Map<String, Object>> byThinkLevel();

    /** 差评原因分布：直接告诉管理员该补文档还是该调 prompt */
    @Select("""
            SELECT
                COALESCE(reason, '未注明')                      AS reason,
                COUNT(*)                                        AS total
            FROM answer_feedback
            WHERE rating = -1
            GROUP BY COALESCE(reason, '未注明')
            ORDER BY total DESC
            """)
    List<Map<String, Object>> byReason();

    /**
     * 知识库缺口清单：差评问题按「去掉标点和空白后的文本」归并。
     *
     * <p>不做归一化的话，"宿舍几点熄灯？" 和 "宿舍几点熄灯" 会算成两条，
     * 缺口永远排不出高低。归并键放在 SQL 里算，避免每加一条反馈就要在 Java 里扫全表。
     */
    @Select("""
            SELECT
                MIN(question)                                   AS question,
                COUNT(*)                                        AS total,
                STRING_AGG(DISTINCT COALESCE(reason, '未注明'), '、') AS reasons,
                MAX(create_time)                                AS last_time,
                STRING_AGG(DISTINCT NULLIF(comment, ''), ' / ') AS comments
            FROM answer_feedback
            WHERE rating = -1 AND question IS NOT NULL
            GROUP BY regexp_replace(lower(question), '[[:space:][:punct:]]', '', 'g')
            ORDER BY total DESC, last_time DESC
            LIMIT 100
            """)
    List<Map<String, Object>> gaps();

    /** 最近 N 天每日好评/差评，用于看板上的趋势小图 */
    @Select("""
            SELECT
                TO_CHAR(create_time, 'MM-DD')                   AS day,
                COUNT(*) FILTER (WHERE rating = 1)              AS good,
                COUNT(*) FILTER (WHERE rating = -1)             AS bad
            FROM answer_feedback
            WHERE create_time >= CURRENT_DATE - INTERVAL '13 days'
            GROUP BY TO_CHAR(create_time, 'MM-DD'), DATE_TRUNC('day', create_time)
            ORDER BY DATE_TRUNC('day', create_time)
            """)
    List<Map<String, Object>> dailyTrend();

    /** 差评明细（管理员排查用），带用户名 */
    @Select("""
            SELECT
                f.id, f.history_id, f.user_id, u.username, f.rating,
                f.reason, f.comment, f.question, f.think_level, f.cached, f.create_time
            FROM answer_feedback f
            LEFT JOIN users u ON u.id = f.user_id
            WHERE f.rating = #{rating}
            ORDER BY f.create_time DESC
            LIMIT #{limit}
            """)
    List<Map<String, Object>> recentByRating(@Param("rating") int rating, @Param("limit") int limit);
}
