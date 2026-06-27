<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">评论管理</h1>
    <div style="margin-bottom:24px;">
        <a href="${pageContext.request.contextPath}/admin/comment/list" class="btn <c:if test="${'评论管理' eq pageTitle}">btn-secondary</c:if>">全部评论</a>
        <a href="${pageContext.request.contextPath}/admin/comment/pending" class="btn <c:if test="${'待审核评论' eq pageTitle}">btn-secondary</c:if>">待审核</a>
    </div>
    <c:if test="${commentGroups == null or fn:length(commentGroups) == 0}">
        <div style="text-align: center; color: #94a3b8; padding: 40px 0;">
            暂无评论。
        </div>
    </c:if>
    <c:if test="${commentGroups != null and fn:length(commentGroups) > 0}">
        <c:forEach items="${commentGroups}" var="entry">
            <div class="card" style="margin-bottom: 20px;">
                <h3 style="font-size: 16px; font-weight: 600; margin-bottom: 12px;">
                    文章ID: <span><c:out value="${entry.key}"/></span> 的评论
                </h3>
                <c:forEach items="${entry.value}" var="comment">
                    <c:if test="${comment.parentId == null or comment.parentId == 0}">
                        <div class="comment-item" style="border-bottom: 1px solid #e2e8f0; padding-bottom: 12px; margin-bottom: 12px;">
                            <div class="comment-header" style="display: flex; justify-content: space-between; align-items: center;">
                                <div class="comment-meta">
                                    <span><c:out value="${comment.nickname}"/></span> · <fmt:formatDate value="${comment.createTime}" pattern="yyyy年MM月dd日 HH:mm"/>
                                    <c:if test="${comment.status == 'PENDING'}">
                                        <span style="color: #f59e0b; background: #fef3c7; padding: 2px 6px; border-radius: 4px; font-size: 12px; margin-left: 8px;" class="comment-status">待审核</span>
                                    </c:if>
                                    <c:if test="${comment.status == 'REJECTED'}">
                                        <span style="color: #ef4444; background: #fee2e2; padding: 2px 6px; border-radius: 4px; font-size: 12px; margin-left: 8px;" class="comment-status">已拒绝</span>
                                    </c:if>
                                </div>
                                <div class="comment-actions">
                                    <!-- 检查是否有回复评论 -->
                                    <c:if test="${hasReplies != null and hasReplies[comment.id] != null and hasReplies[comment.id] == true}">
                                        <button type="button" class="btn btn-secondary toggle-replies-btn" 
                                                data-comment-id="${comment.id}" style="padding: 4px 10px; font-size: 13px; margin-right: 8px;">
                                            <span class="toggle-text">展开回复</span>
                                            <!-- 使用计数map -->
                                            <c:if test="${replyCounts != null and replyCounts[comment.id] != null}">
                                                <span class="reply-count">(${replyCounts[comment.id]})</span>
                                            </c:if>
                                        </button>
                                    </c:if>
                                </div>
                            </div>
                            <div class="comment-content"><c:out value="${comment.content}"/></div>
                            <div style="margin-top: 8px; text-align: right;">
                                <c:if test="${comment.status == 'PENDING'}">
                                    <div>
                                        <a href="#" class="btn approve-btn" data-comment-id="${comment.id}" style="padding: 4px 10px; font-size: 13px; margin-right: 8px;">通过</a>
                                        <a href="#" class="btn btn-secondary reject-btn" data-comment-id="${comment.id}" style="padding: 4px 10px; font-size: 13px; margin-right: 8px;">拒绝</a>
                                    </div>
                                </c:if>
                                <a href="#" class="btn btn-danger delete-btn" data-comment-id="${comment.id}" 
                                   style="padding: 4px 10px; font-size: 13px;">删除</a>
                            </div>
                            
                            <!-- 显示此评论的嵌套回复 -->
                            <c:if test="${comment.children != null and fn:length(comment.children) > 0}">
                                <div class="comment-replies" data-parent-id="${comment.id}" style="margin-left: 30px; margin-top: 16px; display: none;">
                                    <c:forEach items="${comment.children}" var="reply">
                                        <c:set var="comment" value="${reply}" scope="request"/>
                                        <jsp:include page="comment-children-fragment.jsp"/>
                                    </c:forEach>
                                </div>
                            </c:if>
                        </div>
                    </c:if>
                </c:forEach>
            </div>
        </c:forEach>
    </c:if>
</div>

<jsp:include page="common/footer.jsp"/>
<script>
document.addEventListener('DOMContentLoaded', function() {
    // 为所有审核按钮添加事件监听器
    document.querySelectorAll('.approve-btn').forEach(function(btn) {
        btn.addEventListener('click', function(e) {
            e.preventDefault();
            var commentId = this.getAttribute('data-comment-id');
            handleCommentAction(commentId, 'approve', this);
        });
    });
    
    document.querySelectorAll('.reject-btn').forEach(function(btn) {
        btn.addEventListener('click', function(e) {
            e.preventDefault();
            var commentId = this.getAttribute('data-comment-id');
            handleCommentAction(commentId, 'reject', this);
        });
    });
    
    document.querySelectorAll('.delete-btn').forEach(function(btn) {
        btn.addEventListener('click', function(e) {
            e.preventDefault();
            var commentId = this.getAttribute('data-comment-id');
            if (confirm('确定要删除该评论吗？')) {
                handleCommentAction(commentId, 'delete', this);
            }
        });
    });
    
    // 添加评论回复折叠/展开功能
    document.querySelectorAll('.toggle-replies-btn').forEach(function(btn) {
        btn.addEventListener('click', function(e) {
            e.preventDefault();
            var commentId = this.getAttribute('data-comment-id');
            var repliesContainer = document.querySelector('[data-parent-id="' + commentId + '"]');
            var toggleText = this.querySelector('.toggle-text');
            var isVisible = repliesContainer && repliesContainer.style.display !== 'none';
            
            if (repliesContainer) {
                if (isVisible) {
                    repliesContainer.style.display = 'none';
                    toggleText.textContent = '展开回复';
                } else {
                    repliesContainer.style.display = 'block';
                    toggleText.textContent = '收起回复';
                }
            }
        });
    });
});

function handleCommentAction(commentId, action, element) {
    fetch('/admin/comment/' + action + '/' + commentId, {
        method: 'GET',
        headers: {
            'X-Requested-With': 'XMLHttpRequest',
            'Content-Type': 'application/json'
        }
    })
    .then(response => {
        if (response.ok) {
            return response.json();
        } else {
            throw new Error('Network response was not ok');
        }
    })
    .then(data => {
        if(data.success) {
            // 不再刷新整个页面，而是更新相关元素
            updateCommentElement(commentId, action, element);
        } else {
            alert('操作失败：' + (data.message || '未知错误'));
        }
    })
    .catch(error => {
        console.error('Error:', error);
        alert('操作失败，请稍后重试');
    });
}

function updateCommentElement(commentId, action, element) {
    // 查找包含该评论的容器
    var commentElement = null;
    
    // 查找评论元素
    var elementsWithId = document.querySelectorAll('[data-comment-id="' + commentId + '"]');
    for (var i = 0; i < elementsWithId.length; i++) {
        var el = elementsWithId[i];
        if (el.classList.contains('comment-reply-item') || 
            el.closest('.comment-reply-item') ||
            el.closest('[style*="border-bottom"]')) {
            commentElement = el.closest('.comment-reply-item, [style*="border-bottom"]');
            if (commentElement) break;
        }
    }
    
    if (!commentElement) {
        // 如果没有找到，使用更通用的选择器
        var tempBtn = document.querySelector('[data-comment-id="' + commentId + '"]');
        if (tempBtn) {
            commentElement = tempBtn.closest('.comment-reply-item, [style*="border-bottom"]');
        }
    }
    
    if (commentElement) {
        if (action === 'delete') {
            // 添加淡出效果然后删除元素
            commentElement.style.transition = 'opacity 0.3s ease-out';
            commentElement.style.opacity = '0';
            setTimeout(() => {
                commentElement.remove();
                
                // 检查父回复容器是否为空，如果为空则隐藏折叠按钮
                var parentContainer = commentElement.closest('.comment-replies');
                if (parentContainer && parentContainer.children.length === 0) {
                    var parentDiv = parentContainer.parentElement;
                    var parentCommentId = parentContainer.getAttribute('data-parent-id');
                    if (parentCommentId) {
                        var parentToggleBtn = document.querySelector('.toggle-replies-btn[data-comment-id="' + parentCommentId + '"]');
                        if (parentToggleBtn) {
                            parentToggleBtn.style.display = 'none';
                        }
                    }
                }
            }, 300);
        } else if (action === 'approve' || action === 'reject') {
            // 更新状态标记
            var statusElements = commentElement.querySelectorAll('.comment-status');
            for (var j = 0; j < statusElements.length; j++) {
                statusElements[j].remove();
            }
            
            // 添加新的状态标记
            var metaDiv = commentElement.querySelector('.comment-meta');
            if (metaDiv) {
                var statusText = action === 'approve' ? '已通过' : '已拒绝';
                var colorStyle = action === 'approve' ? 'color: #10b981; background: #d1fae5;' : 'color: #ef4444; background: #fee2e2;';
                
                var newStatusSpan = document.createElement('span');
                newStatusSpan.textContent = statusText;
                newStatusSpan.style.cssText = colorStyle + 'padding: 2px 6px; border-radius: 4px; font-size: 12px; margin-left: 8px;';
                newStatusSpan.className = 'comment-status';
                metaDiv.appendChild(newStatusSpan);
            }
            
            // 隐藏操作按钮
            var approveBtn = commentElement.querySelector('.approve-btn');
            var rejectBtn = commentElement.querySelector('.reject-btn');
            var deleteBtn = commentElement.querySelector('.delete-btn');
            if (approveBtn) approveBtn.style.display = 'none';
            if (rejectBtn) rejectBtn.style.display = 'none';
            if (deleteBtn) {
                deleteBtn.textContent = '删除';
            }
        }
    }
}
</script>