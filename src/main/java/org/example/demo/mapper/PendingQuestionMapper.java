package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.vo.PendingQuestionVO;

import java.util.List;

@Mapper
public interface PendingQuestionMapper extends BaseMapper<org.example.demo.entity.PendingQuestion> {

    /**
     * 待解答列表（联表补学生名/部门名/答题人名）。
     * <p>
     * 角色过滤在 SQL 里做而不是查全量再内存过滤：公共池 + 本部门 + 已解答历史
     * 合起来可能上千条，分页必须下推到数据库才有意义。
     * scope 取值：'ADMIN'（全部）/ 'DEPT'（本部门+公共池）/ 'MINE'（只看自己提的）。
     */
    @Select("""
            <script>
            SELECT p.id, p.user_id AS userId, u.username AS studentName,
                   p.session_id AS sessionId, p.history_id AS historyId,
                   p.question, p.status, p.answer,
                   p.suggested_department_id AS suggestedDepartmentId,
                   sd.name AS suggestedDepartmentName,
                   p.chosen_department_id AS chosenDepartmentId,
                   cd.name AS chosenDepartmentName,
                   p.answered_by AS answeredBy, au.username AS answeredByName,
                   p.answered_at AS answeredAt, p.document_id AS documentId,
                   p.create_time AS createTime
            FROM pending_questions p
            LEFT JOIN users u  ON u.id = p.user_id
            LEFT JOIN departments sd ON sd.id = p.suggested_department_id
            LEFT JOIN departments cd ON cd.id = p.chosen_department_id
            LEFT JOIN users au ON au.id = p.answered_by
            WHERE 1 = 1
            <if test="scope == 'MINE'">
              AND p.user_id = #{userId}
            </if>
            <if test="scope == 'DEPT'">
              AND (p.chosen_department_id = #{departmentId}
                   OR (p.chosen_department_id IS NULL AND p.status = 0))
            </if>
            <if test="status != null">
              AND p.status = #{status}
            </if>
            ORDER BY p.status ASC, p.create_time DESC
            LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<PendingQuestionVO> selectPage(@Param("scope") String scope,
                                       @Param("userId") Long userId,
                                       @Param("departmentId") Long departmentId,
                                       @Param("status") Integer status,
                                       @Param("size") int size,
                                       @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM pending_questions p WHERE 1 = 1
            <if test="scope == 'MINE'">
              AND p.user_id = #{userId}
            </if>
            <if test="scope == 'DEPT'">
              AND (p.chosen_department_id = #{departmentId}
                   OR (p.chosen_department_id IS NULL AND p.status = 0))
            </if>
            <if test="status != null">
              AND p.status = #{status}
            </if>
            </script>
            """)
    long countPage(@Param("scope") String scope,
                   @Param("userId") Long userId,
                   @Param("departmentId") Long departmentId,
                   @Param("status") Integer status);

    /** 幂等去重：同一学生 7 天内提交过同样的问题（待解答中）就不再重复建单 */
    @Select("""
            SELECT count(*) FROM pending_questions
            WHERE user_id = #{userId} AND question = #{question}
              AND status = 0 AND create_time > now() - interval '7 days'
            """)
    long countRecentDuplicate(@Param("userId") Long userId, @Param("question") String question);

    /**
     * 部门线索：拒答时按候选分块所属文档的部门计数，取出现次数最多的部门。
     * 没有带部门的候选（历史爬取文档都是 NULL）时返回 NULL。
     */
    @Select("""
            <script>
            SELECT x.department_id FROM (
                SELECT doc.department_id, count(*) AS c
                FROM documents doc
                WHERE doc.id IN (<foreach collection='documentIds' item='did' separator=','>#{did}</foreach>)
                  AND doc.department_id IS NOT NULL
                GROUP BY doc.department_id
                ORDER BY c DESC
                LIMIT 1
            ) x
            </script>
            """)
    Long selectDepartmentByDocuments(@Param("documentIds") List<Long> documentIds);
}
