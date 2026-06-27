package org.example.service.impl;

import org.example.entity.Comment;
import org.example.mapper.CommentMapper;
import org.example.service.CommentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CommentServiceImpl implements CommentService {

    private final CommentMapper commentMapper;

    public CommentServiceImpl(CommentMapper commentMapper) {
        this.commentMapper = commentMapper;
    }

    @Override
    @Transactional
    public void save(Comment comment) {
        if (comment.getParentId() == null) {
            comment.setLevel(0);
        } else {
            Comment parent = commentMapper.findById(comment.getParentId());
            if (parent != null) {
                comment.setLevel(Math.min(parent.getLevel() + 1, 10));
            } else {
                comment.setLevel(1);
            }
        }
        if (comment.getStatus() == null) {
            comment.setStatus("PENDING");
        }
        commentMapper.insert(comment);
    }
    @Override//一篇文章的所有评论
    public List<Comment> listByArticleId(Long articleId) {
        return commentMapper.listByArticleId(articleId);
    }

    @Override//一个评论下的子评论
    public List<Comment> listByParentId(Long parentId) {
        return commentMapper.listByParentId(parentId);
    }

    @Override//所有评论
    public List<Comment> listAll() {
        return commentMapper.findAll();
    }

    @Override
    @Transactional//删评
    public void deleteById(Long id) {
        commentMapper.deleteById(id);
        List<Comment> childComments = commentMapper.listByParentId(id);
        for (Comment child : childComments) {
            deleteById(child.getId());
        }
    }

    @Override//id锁评
    public Comment getById(Long id) {
        return commentMapper.findById(id);
    }

    @Override
    @Transactional//更新
    public void updateStatus(Long id, String status) {
        commentMapper.updateStatus(id, status);
    }

    @Override//所有待审评论
    public List<Comment> listPendingComments() {
        return commentMapper.findPendingComments();
    }
    
    @Override//文章锁评
    public Map<Long, List<Comment>> groupCommentsByArticle() {
        List<Comment> allComments = commentMapper.findAll();
        return allComments.stream().collect(Collectors.groupingBy(Comment::getArticleId));
    }
    
    @Override//文章锁待审核评
    public Map<Long, List<Comment>> groupPendingCommentsByArticle() {
        List<Comment> pendingComments = commentMapper.findPendingComments();
        return pendingComments.stream()
                .collect(Collectors.groupingBy(Comment::getArticleId));
    }
    
    @Override//统评
    public int countByArticleId(Long articleId) {
        List<Comment> allComments = commentMapper.listByArticleId(articleId);
        return (int) allComments.stream()
                .filter(comment -> comment.getParentId() == null || comment.getParentId() == 0)
                .count();
    }
    
    @Override//有无回复
    public Map<Long, Boolean> getCommentHasRepliesMap(List<Comment> comments) {
        return comments.stream()
                .collect(Collectors.toMap(
                    Comment::getId,
                    comment -> comments.stream()
                            .anyMatch(reply -> reply.getParentId() != null && reply.getParentId().equals(comment.getId())),
                    (existing, replacement) -> existing
                ));
    }
    
    @Override//统评的评
    public Map<Long, Integer> getCommentReplyCountsMap(List<Comment> comments) {
        return comments.stream()
                .collect(Collectors.toMap(
                    Comment::getId,
                    comment -> (int) comments.stream()
                            .filter(reply -> reply.getParentId() != null && reply.getParentId().equals(comment.getId()))
                            .count(),
                    (existing, replacement) -> existing
                ));
    }
    
    @Override//评论列表构建
    public List<Comment> buildNestedComments(List<Comment> comments) {
        Map<Long, List<Comment>> commentsByParent = comments.stream()
                .collect(Collectors.groupingBy(
                    comment -> comment.getParentId() != null ? comment.getParentId() : 0L
                ));
        List<Comment> topLevelComments = comments.stream()
                .filter(comment -> comment.getParentId() == null || comment.getParentId() == 0)
                .sorted((c1, c2) -> c2.getCreateTime().compareTo(c1.getCreateTime())) // 按时间倒序排列
                .toList();

        for (Comment comment : topLevelComments) {
            buildChildren(comment, commentsByParent);
        }
        
        return topLevelComments;
    }

    private void buildChildren(Comment parent, Map<Long, List<Comment>> commentsByParent) {//子评
        List<Comment> children = commentsByParent.get(parent.getId());
        if (children != null && !children.isEmpty()) {
            children.sort((c1, c2) -> c2.getCreateTime().compareTo(c1.getCreateTime()));
            parent.setChildren(children);
            for (Comment child : children) {
                buildChildren(child, commentsByParent);
            }
        }
    }
}