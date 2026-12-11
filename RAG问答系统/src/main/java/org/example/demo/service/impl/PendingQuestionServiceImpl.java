package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.dto.SubmitQuestionRequest;
import org.example.demo.entity.Department;
import org.example.demo.entity.PendingQuestion;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.PendingQuestionMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.service.KnowledgeService;
import org.example.demo.service.PermissionService;
import org.example.demo.service.PendingQuestionService;
import org.example.demo.vo.PendingQuestionVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PendingQuestionServiceImpl implements PendingQuestionService {

    private static final int MAX_QUESTION_LEN = 500;
    private static final int MIN_ANSWER_LEN = 5;
    private static final int MAX_ANSWER_LEN = 5000;

    private final PendingQuestionMapper pendingQuestionMapper;
    private final DepartmentMapper departmentMapper;
    private final UserMapper userMapper;
    private final KnowledgeService knowledgeService;
    /**
     * 回答权限改为按权限点判定，不再按角色名硬编码：
     * 只有这样「给某个账号单独授予 pending:answer」才会真的生效，
     * 否则权限配置页上的账号级授权会变成一张写着好看的空头支票。
     */
    private final PermissionService permissionService;

    @Override
    public boolean submit(Long userId, SubmitQuestionRequest request) {
        String question = request.getQuestion() == null ? "" : request.getQuestion().trim();
        if (question.isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        if (question.length() > MAX_QUESTION_LEN) {
            throw new IllegalArgumentException("问题过长（≤" + MAX_QUESTION_LEN + " 字）");
        }
        // 学生刷按钮不产生一堆重复单：7 天内同问题待解答中只留一条
        if (pendingQuestionMapper.countRecentDuplicate(userId, question) > 0) {
            return false;
        }

        PendingQuestion pending = new PendingQuestion();
        pending.setUserId(userId);
        pending.setSessionId(request.getSessionId());
        pending.setHistoryId(request.getHistoryId());
        pending.setQuestion(question);
        pending.setSuggestedDepartmentId(request.getSuggestedDepartmentId());
        // 学生没选部门 = 交给公共池（NULL），任何部门可认领
        pending.setChosenDepartmentId(request.getChosenDepartmentId());
        pending.setStatus(0);
        pendingQuestionMapper.insert(pending);

        log.info("待解答问题提交：id={}，学生={}，自选部门={}，建议部门={}",
                pending.getId(), userId, request.getChosenDepartmentId(),
                request.getSuggestedDepartmentId());
        return true;
    }

    @Override
    public Page<PendingQuestionVO> list(Long userId, String role, Long departmentId,
                                        Integer status, int page, int size) {
        String scope;
        boolean canAnswer = permissionService.hasPermission(userId, role, "pending:answer");
        if ("ADMIN".equals(role)) {
            scope = "ADMIN";
        } else if (canAnswer && departmentId != null) {
            // 有答疑权限且绑定了部门：本部门直派 + 公共池
            scope = "DEPT";
        } else {
            // 其余（含"有答疑权限但未绑部门"的账号）：只看自己提交的
            scope = "MINE";
        }

        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        long total = pendingQuestionMapper.countPage(scope, userId, departmentId, status);
        List<PendingQuestionVO> records = pendingQuestionMapper.selectPage(
                scope, userId, departmentId, status, safeSize, (safePage - 1) * safeSize);

        Page<PendingQuestionVO> result = new Page<>(safePage, safeSize);
        result.setTotal(total);
        result.setRecords(records);
        return result;
    }

    @Override
    @Transactional
    public Long answer(Long id, Long userId, String role, Long departmentId, String answerText) {
        PendingQuestion pending = requirePending(id);
        if (pending.getStatus() == null || pending.getStatus() != 0) {
            throw new IllegalArgumentException("该问题已处理，不能重复回答");
        }
        boolean canAnswer = requireAnswerPermission(pending, userId, role, departmentId);

        String answer = answerText == null ? "" : answerText.trim();
        if (answer.length() < MIN_ANSWER_LEN) {
            throw new IllegalArgumentException("回答过短（至少 " + MIN_ANSWER_LEN + " 字）");
        }
        if (answer.length() > MAX_ANSWER_LEN) {
            throw new IllegalArgumentException("回答过长（≤" + MAX_ANSWER_LEN + " 字）");
        }

        // 部门管理员认领公共池问题时回填部门归属：之后这条问题在本部门历史里可追溯
        Long answeredDeptId = pending.getChosenDepartmentId();
        if (answeredDeptId == null && canAnswer) {
            answeredDeptId = departmentId;
        }

        // 先「抢占」再入库：条件更新 WHERE status = 0 是并发下唯一的仲裁点——
        // 两个部门管理员同时点回答时，数据库只会让一个 UPDATE 命中（affected=1），
        // 另一个拿到 0 直接失败。不能用「先查 status 再 updateById」：
        // 两个事务的检查都可能通过，后写的会把先答的内容覆盖掉。
        int affected = pendingQuestionMapper.update(null,
                new LambdaUpdateWrapper<PendingQuestion>()
                        .eq(PendingQuestion::getId, id)
                        .eq(PendingQuestion::getStatus, 0)
                        .set(PendingQuestion::getAnswer, answer)
                        .set(PendingQuestion::getAnsweredBy, userId)
                        .set(PendingQuestion::getAnsweredAt, LocalDateTime.now())
                        .set(PendingQuestion::getStatus, 1)
                        .set(PendingQuestion::getChosenDepartmentId, answeredDeptId));
        if (affected == 0) {
            throw new IllegalArgumentException("该问题已被其他管理员抢先回答，请刷新列表");
        }

        // 抢到之后才入知识库：问+答拼成一段完整文本，走与普通文档同一套
        // 切分→父块→向量化→摘要管线。学生下次问同样的问题，问题部分与
        // 查询高相似，直接命中这段答疑。
        String deptName = departmentName(answeredDeptId);
        String filename = "部门答疑_" + (deptName == null ? "公共" : deptName) + "_"
                + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                + "_" + pending.getId() + ".md";
        String text = "问题：" + pending.getQuestion()
                + "\n\n答复（" + (deptName == null ? "学校" : deptName) + "）：" + answer
                + "\n\n以上答复由" + (deptName == null ? "学校" : deptName)
                + "于 " + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                + " 通过待解答流转答复，可作为该问题的权威依据。";
        Long documentId = knowledgeService.ingestTextDocument(
                filename, text, userId, answeredDeptId);

        // 回写入库文档号（失败也不回滚抢占——回答已成立，文档号是溯源辅助信息）
        pendingQuestionMapper.update(null,
                new LambdaUpdateWrapper<PendingQuestion>()
                        .eq(PendingQuestion::getId, id)
                        .set(PendingQuestion::getDocumentId, documentId));

        log.info("待解答问题已回答并入库：id={}，回答人={}，文档ID={}", id, userId, documentId);
        return documentId;
    }

    @Override
    public void close(Long id, Long userId, String role, Long departmentId) {
        PendingQuestion pending = requirePending(id);
        if (pending.getStatus() == null || pending.getStatus() != 0) {
            throw new IllegalArgumentException("该问题已处理，不能关闭");
        }
        boolean isOwner = pending.getUserId() != null && pending.getUserId().equals(userId);
        boolean isAdmin = "ADMIN".equals(role);
        boolean canAnswer = permissionService.hasPermission(userId, role, "pending:answer")
                && (pending.getChosenDepartmentId() == null
                    || pending.getChosenDepartmentId().equals(departmentId));
        if (!isOwner && !isAdmin && !canAnswer) {
            throw new IllegalArgumentException("无权关闭该问题");
        }
        pending.setStatus(2);
        pendingQuestionMapper.updateById(pending);
        log.info("待解答问题关闭：id={}，操作人={}（{}）", id, userId, role);
    }

    private PendingQuestion requirePending(Long id) {
        PendingQuestion pending = id == null ? null : pendingQuestionMapper.selectById(id);
        if (pending == null) {
            throw new IllegalArgumentException("问题不存在");
        }
        return pending;
    }

    /**
     * 回答权限：超管任意；有 {@code pending:answer} 的账号可答「本部门直派 + 公共池」。
     *
     * @return 是否属于"部门身份"（true 时认领公共池会把问题归到本人部门）
     */
    private boolean requireAnswerPermission(PendingQuestion pending, Long userId,
                                            String role, Long departmentId) {
        if ("ADMIN".equals(role)) {
            return true;
        }
        if (!permissionService.hasPermission(userId, role, "pending:answer")) {
            throw new IllegalArgumentException("没有部门答疑权限，请联系超级管理员分配");
        }
        if (departmentId == null) {
            // 没有部门归属的账号（如被单独授权的教师）只能答公共池，
            // 不能把问题据为某个部门的成果
            if (pending.getChosenDepartmentId() != null) {
                throw new IllegalArgumentException("该问题指定了部门，你没有部门归属，无权回答");
            }
            return false;
        }
        Long chosen = pending.getChosenDepartmentId();
        if (chosen != null && !chosen.equals(departmentId)) {
            throw new IllegalArgumentException("该问题属于其他部门，无权回答");
        }
        // chosen == NULL：公共池，任何有答疑权限的部门管理员可认领
        return true;
    }

    private String departmentName(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        Department department = departmentMapper.selectById(departmentId);
        return department == null ? null : department.getName();
    }
}
