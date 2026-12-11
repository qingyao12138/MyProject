package org.example.demo.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.AnswerQuestionRequest;
import org.example.demo.dto.SubmitQuestionRequest;
import org.example.demo.service.DepartmentService;
import org.example.demo.service.PendingQuestionService;
import org.example.demo.util.AuthUtils;
import org.example.demo.vo.PendingQuestionVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 待解答问题接口。
 * <p>
 * 角色过滤与回答权限在 Service 里按角色判定（ADMIN 全部 / DEPT_ADMIN 本部门+公共池 /
 * 学生只看自己的）。回答成功后返回入库文档 id，表示知识已沉淀。
 */
@RestController
@RequestMapping("/api/pending-questions")
@RequiredArgsConstructor
public class PendingQuestionController {

    private final PendingQuestionService pendingQuestionService;
    private final DepartmentService departmentService;

    /** 学生提交（拒答页「提交给部门解答」按钮） */
    @PostMapping
    public Result<Map<String, Object>> submit(@RequestBody SubmitQuestionRequest request,
                                              Authentication authentication) {
        Long userId = userId(authentication);
        boolean created = pendingQuestionService.submit(userId, request);
        return Result.success(Map.of(
                "created", created,
                "message", created ? "已提交，等待部门解答" : "该问题已在待解答中，无需重复提交"));
    }

    /** 列表：role 决定范围；status 可选（0 待解答 / 1 已解答 / 2 已关闭） */
    @GetMapping
    public Result<Page<PendingQuestionVO>> list(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size,
                                                @RequestParam(required = false) Integer status,
                                                Authentication authentication) {
        Long userId = userId(authentication);
        String role = roleOf(authentication);
        Long departmentId = "DEPT_ADMIN".equals(role)
                ? departmentService.departmentOf(userId) : null;
        return Result.success(pendingQuestionService.list(userId, role, departmentId,
                status, page, size));
    }

    /** 部门管理员/超管回答（回答直接切块向量化入知识库） */
    @PutMapping("/{id}/answer")
    @AuditLog(module = "部门答疑", action = "回答问题")
    public Result<Map<String, Object>> answer(@PathVariable Long id,
                                              @RequestBody AnswerQuestionRequest request,
                                              Authentication authentication) {
        Long userId = userId(authentication);
        String role = roleOf(authentication);
        Long departmentId = "DEPT_ADMIN".equals(role)
                ? departmentService.departmentOf(userId) : null;
        Long documentId = pendingQuestionService.answer(id, userId, role, departmentId,
                request.getAnswer());
        return Result.success(Map.of(
                "documentId", documentId,
                "message", "回答已发布并加入知识库，之后学生提问可直接检索到"));
    }

    /** 关闭无效/重复问题（管理员或提问者本人） */
    @PutMapping("/{id}/close")
    @AuditLog(module = "部门答疑", action = "关闭问题")
    public Result<Void> close(@PathVariable Long id, Authentication authentication) {
        Long userId = userId(authentication);
        String role = roleOf(authentication);
        Long departmentId = "DEPT_ADMIN".equals(role)
                ? departmentService.departmentOf(userId) : null;
        pendingQuestionService.close(id, userId, role, departmentId);
        return Result.success();
    }

    private Long userId(Authentication authentication) {
        return AuthUtils.userId(authentication);
    }

    private String roleOf(Authentication authentication) {
        return AuthUtils.roleOf(authentication);
    }
}
