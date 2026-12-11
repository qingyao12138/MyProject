package org.example.demo.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.demo.dto.SubmitQuestionRequest;
import org.example.demo.vo.PendingQuestionVO;

/**
 * 待解答问题流转。
 * <p>
 * 权限模型：学生提交/查看自己的；DEPT_ADMIN 看「本部门直派 + 公共池」并回答；
 * ADMIN 看全部。回答会直接切块向量化进知识库（见 KnowledgeService#ingestTextDocument）。
 */
public interface PendingQuestionService {

    /**
     * 学生提交待解答问题（同一问题 7 天内待解答中不重复建单）。
     *
     * @return true=新建成功；false=重复提交（前端提示"已提交过"）
     */
    boolean submit(Long userId, SubmitQuestionRequest request);

    /**
     * 分页列表。scope 由调用方按角色决定：ADMIN=全部，DEPT_ADMIN=本部门+公共池，
     * 学生=只看自己的。
     */
    Page<PendingQuestionVO> list(Long userId, String role, Long departmentId,
                                 Integer status, int page, int size);

    /**
     * 部门管理员/超管回答问题：写回答 → 标记已解答 → 回答切块向量化入知识库。
     *
     * @return 入库生成的文档 id
     */
    Long answer(Long id, Long userId, String role, Long departmentId, String answerText);

    /** 关闭（无效/重复）：ADMIN、问题所属部门管理员、或提问者本人可操作 */
    void close(Long id, Long userId, String role, Long departmentId);
}
