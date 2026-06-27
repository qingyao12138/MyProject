package org.example.controller;

import org.example.entity.Comment;
import org.example.entity.User;
import org.example.service.CommentService;
import org.example.service.CategoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpSession;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class CommentController {

    private final CommentService commentService;
    private final CategoryService categoryService;

    public CommentController(CommentService commentService, CategoryService categoryService) {
        this.commentService = commentService;
        this.categoryService = categoryService;
    }

    @PostMapping("/comment/add")
    @ResponseBody
    public ResponseEntity<String> add(Comment comment, HttpSession session) {
        User user = (User) session.getAttribute("currentUser");
        if (user != null) {
            // 使用登录用户的用户名作为昵称
            comment.setNickname(user.getUsername());
        }
        // 保存评论，默认为待审核状态
        commentService.save(comment);
        return ResponseEntity.ok("{\"success\": true}");
    }

    @GetMapping("/admin/comment/list")
    public String list(Model model, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null || !currentUser.isAdmin()) {
            model.addAttribute("message", "您没有权限访问此页面");
            model.addAttribute("pageTitle", "无权限");
            return "error";
        }
        Map<Long, List<Comment>> commentGroups = commentService.groupCommentsByArticle();
        
        // 为每篇文章的评论构建嵌套结构
        Map<Long, List<Comment>> nestedCommentGroups = commentGroups.entrySet().stream()
                .collect(Collectors.toMap(
                    Map.Entry::getKey,
                    entry -> commentService.buildNestedComments(entry.getValue())
                ));
        
        model.addAttribute("commentGroups", nestedCommentGroups);
        List<Comment> allComments = commentGroups.values().stream()
                .flatMap(List::stream)
                .toList();
        model.addAttribute("hasReplies", commentService.getCommentHasRepliesMap(allComments));
        model.addAttribute("replyCounts", commentService.getCommentReplyCountsMap(allComments));
        
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "评论管理");
        return "comment-list";
    }

    //待审核评论列表
    @GetMapping("/admin/comment/pending")
    public String pendingList(Model model, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        // 检查是否为管理员
        if (currentUser == null || !currentUser.isAdmin()) {
            model.addAttribute("message", "您没有权限访问此页面");
            model.addAttribute("pageTitle", "无权限");
            return "error";
        }
        
        Map<Long, List<Comment>> commentGroups = commentService.groupPendingCommentsByArticle();
        
        // 为每篇文章的评论构建嵌套结构
        Map<Long, List<Comment>> nestedCommentGroups = commentGroups.entrySet().stream()
                .collect(Collectors.toMap(
                    Map.Entry::getKey,
                    entry -> commentService.buildNestedComments(entry.getValue())
                ));
        
        model.addAttribute("commentGroups", nestedCommentGroups);
        
        // 收集所有评论以生成回复信息
        List<Comment> allComments = commentGroups.values().stream()
                .flatMap(List::stream)
                .toList();
        
        model.addAttribute("hasReplies", commentService.getCommentHasRepliesMap(allComments));
        model.addAttribute("replyCounts", commentService.getCommentReplyCountsMap(allComments));
        
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "待审核评论");
        return "comment-list";
    }

    //审核评论
    @GetMapping("/admin/comment/approve/{id}")
    @ResponseBody
    public ResponseEntity<String> approve(@PathVariable("id") Long id, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        // 检查是否为管理员
        if (currentUser == null || !currentUser.isAdmin()) {
            return ResponseEntity.status(403).body("{\"success\": false, \"message\": \"您没有权限执行此操作\"}");
        }
        
        commentService.updateStatus(id, "APPROVED");
        return ResponseEntity.ok("{\"success\": true}");
    }

    //拒绝评论
    @GetMapping("/admin/comment/reject/{id}")
    @ResponseBody
    public ResponseEntity<String> reject(@PathVariable("id") Long id, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        // 检查是否为管理员
        if (currentUser == null || !currentUser.isAdmin()) {
            return ResponseEntity.status(403).body("{\"success\": false, \"message\": \"您没有权限执行此操作\"}");
        }
        
        commentService.updateStatus(id, "REJECTED");
        return ResponseEntity.ok("{\"success\": true}");
    }

    //删除评论
    @GetMapping("/admin/comment/delete/{id}")
    @ResponseBody
    public ResponseEntity<String> delete(@PathVariable("id") Long id, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        // 检查是否为管理员
        if (currentUser == null || !currentUser.isAdmin()) {
            return ResponseEntity.status(403).body("{\"success\": false, \"message\": \"您没有权限执行此操作\"}");
        }
        
        Comment comment = commentService.getById(id);
        commentService.deleteById(id);
        return ResponseEntity.ok("{\"success\": true}");
    }
}