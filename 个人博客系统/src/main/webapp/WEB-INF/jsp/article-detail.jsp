<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<!-- 文章内容区域 -->
<div class="card">
    <!-- 文章标题 -->
    <h1 class="page-title"><c:out value="${article.title}"/></h1>
    <!-- 文章元信息（浏览量、创建时间、更新时间） -->
    <div class="card-meta">
        浏览量：<span><c:out value="${article.viewCount}"/></span> · 
        创建时间：<fmt:formatDate value="${article.createTime}" pattern="yyyy年MM月dd日 HH:mm"/> · 
        更新时间：<fmt:formatDate value="${article.updateTime}" pattern="yyyy年MM月dd日 HH:mm"/>
        <!-- 显示隐藏状态 -->
        <c:if test="${article.isHidden == 1}">
            <span style="color: #ef4444; background: #fee2e2; padding: 2px 6px; border-radius: 4px; font-size: 12px; margin-left: 8px;">[已隐藏]</span>
        </c:if>
    </div>
    <!-- 如果文章被隐藏且当前用户不是管理员，则显示警告信息 -->
    <c:if test="${article.isHidden == 1 and (sessionScope.currentUser == null or !sessionScope.currentUser.admin)}">
        <div style="background: #fee2e2; color: #b91c1c; padding: 12px; border-radius: 8px; margin: 16px 0;">
            <p>⚠️ 此文章已被管理员隐藏</p>
        </div>
    </c:if>
    <!-- 文章内容 -->
    <div class="article-content" 
         <c:if test="${article.isHidden == 1 and (sessionScope.currentUser == null or !sessionScope.currentUser.admin)}">
         style="display: none;"
         </c:if>
    >
        <c:out value="${article.content}" escapeXml="false"/>
    </div>
</div>

<!-- 评论区域 -->
<div class="card">
    <h2 style="font-size: 18px; font-weight: 600; margin-bottom: 16px;">评论互动</h2>
    
    <!-- 分页评论 -->
    <c:if test="${fn:length(allComments) == 0}">
        <div style="text-align: center; color: #94a3b8; padding: 32px 0;">
            还没有评论，抢沙发～
        </div>
    </c:if>
    
    <!-- 评论列表 -->
    <c:if test="${fn:length(nestedComments) > 0}">
        <div class="comment-list">
            <c:forEach items="${nestedComments}" var="comment">
                <div class="comment-item comment-level-0">
                    <!-- 评论元信息（昵称、时间、状态） -->
                    <div class="comment-meta">
                        <span><c:out value="${comment.nickname}"/></span> · <fmt:formatDate value="${comment.createTime}" pattern="yyyy年MM月dd日 HH:mm"/>
                        <!-- 显示评论状态 -->
                        <c:if test="${comment.status == 'PENDING'}">
                            <span class="comment-status pending">待审核</span>
                        </c:if>
                        <c:if test="${comment.status == 'REJECTED'}">
                            <span class="comment-status rejected">已拒绝</span>
                        </c:if>
                        <c:if test="${comment.status == 'APPROVED'}">
                            <span class="comment-status approved">已通过</span>
                        </c:if>
                    </div>
                    <!-- 评论内容 -->
                    <div class="comment-content"><c:out value="${comment.content}"/></div>
                    <!-- 评论操作按钮 -->
                    <div class="comment-actions">
                        <!-- 管理员可以审核评论 -->
                        <c:if test="${sessionScope.currentUser != null and sessionScope.currentUser.admin and comment.status == 'PENDING'}">
                            <a href="#" class="btn approve-btn" data-comment-id="${comment.id}">通过</a>
                            <a href="#" class="btn btn-secondary reject-btn" data-comment-id="${comment.id}">拒绝</a>
                        </c:if>
                        <c:if test="${sessionScope.currentUser != null}">
                            <a href="#" class="btn btn-secondary" onclick="showReplyForm(${comment.id}); return false;">回复</a>
                        </c:if>
                    </div>
                    <!-- 回复表单，初始隐藏 -->
                    <c:if test="${sessionScope.currentUser != null}">
                        <div id="reply-form-${comment.id}" class="reply-form" style="margin-top: 16px; display: none;">
                            <form class="comment-form" articleId="${article.id}" parentId="${comment.id}" nickname="${sessionScope.currentUser.username}">
                                <input type="hidden" name="articleId" value="${article.id}"/>
                                <input type="hidden" name="parentId" value="${comment.id}"/>
                                <input type="hidden" name="nickname" value="${sessionScope.currentUser.username}"/>
                                <div class="form-group">
                                    <label>回复内容</label>
                                    <textarea name="content" class="form-control" placeholder="回复..." required></textarea>
                                </div>
                                <button type="button" class="btn submit-btn" style="font-size: 13px;" onclick="submitComment(this, ${comment.id});">发表回复</button>
                                <button type="button" class="btn btn-secondary" style="font-size: 13px;" onclick="hideReplyForm(${comment.id});">取消</button>
                            </form>
                        </div>
                    </c:if>
                    <!-- 显示此评论的回复数 -->
                    <div style="margin-top: 10px;">
                        <c:set var="replyCount" value="${replyCounts[comment.id] != null ? replyCounts[comment.id] : 0}"/>
                        <c:if test="${replyCount > 0}">
                            <a href="#" onclick="toggleReplies(${comment.id}); return false;" style="color: #3b82f6; font-size: 14px; text-decoration: none;">
                                <span>共 ${replyCount} 条回复</span>
                                <span id="reply-toggle-${comment.id}" style="margin-left: 5px;">▼</span>
                            </a>
                        </c:if>
                    </div>
                    <!-- 显示此评论的嵌套回复 -->
                    <div id="replies-${comment.id}" class="comment-replies" style="display: none;">
                        <jsp:include page="comment-children.jsp">
                            <jsp:param name="comments" value="${allComments}"/>
                            <jsp:param name="parentId" value="${comment.id}"/>
                            <jsp:param name="level" value="1"/>
                        </jsp:include>
                    </div>
                </div>
            </c:forEach>
        </div>
    </c:if>
    
    <!-- 分页导航 -->
    <c:if test="${totalPages > 1}">
        <div style="text-align: center; margin-top: 24px;">
            <div style="display: inline-block; padding: 8px 12px; background: #f1f5f9; border-radius: 6px;">
                <c:if test="${currentPage > 1}">
                    <a href="${pageContext.request.contextPath}/article/${article.id}?pageNum=${currentPage - 1}" class="btn btn-secondary" style="margin-right: 8px;">上一页</a>
                </c:if>
                <span style="margin: 0 12px; color: #64748b;">第 ${currentPage} 页，共 ${totalPages} 页</span>
                <c:if test="${currentPage < totalPages}">
                    <a href="${pageContext.request.contextPath}/article/${article.id}?pageNum=${currentPage + 1}" class="btn btn-secondary" style="margin-left: 8px;">下一页</a>
                </c:if>
            </div>
        </div>
    </c:if>

    <!-- 顶部评论表单 -->
    <c:if test="${sessionScope.currentUser != null}">
        <div style="margin-top:24px;">
            <form class="comment-form" id="main-comment-form" articleId="${article.id}" nickname="${sessionScope.currentUser.username}">
                <input type="hidden" name="articleId" value="${article.id}"/>
                <input type="hidden" name="nickname" value="${sessionScope.currentUser.username}"/>
                <div class="form-group">
                    <label>评论内容</label>
                    <textarea name="content" class="form-control" placeholder="说点什么吧～" required></textarea>
                </div>
                <button type="button" class="btn submit-btn">发表评论</button>
            </form>
        </div>
    </c:if>
    
    <!-- 未登录用户提示 -->
    <c:if test="${sessionScope.currentUser == null}">
        <div style="margin-top:24px;text-align: center;padding: 32px 0;">
            <p>请<a href="${pageContext.request.contextPath}/login" class="btn btn-secondary">登录</a>后发表评论</p>
        </div>
    </c:if>
</div>

<jsp:include page="common/footer.jsp"/>
<script>
// 显示回复表单函数
function showReplyForm(commentId) {
    // 隐藏所有回复表单
    document.querySelectorAll('.reply-form').forEach(function(form) {
        form.style.display = 'none';
    });
    // 显示当前评论的回复表单
    document.getElementById('reply-form-' + commentId).style.display = 'block';
}

// 隐藏回复表单函数
function hideReplyForm(commentId) {
    document.getElementById('reply-form-' + commentId).style.display = 'none';
}

// 切换回复显示/隐藏函数
function toggleReplies(commentId) {
    var repliesDiv = document.getElementById('replies-' + commentId);
    var toggleSpan = document.getElementById('reply-toggle-' + commentId);
    
    if (repliesDiv && toggleSpan) {
        if (repliesDiv.style.display === 'none' || repliesDiv.style.display === '') {
            repliesDiv.style.display = 'block';
            toggleSpan.textContent = '▲';
        } else {
            repliesDiv.style.display = 'none';
            toggleSpan.textContent = '▼';
        }
    } else {
        // 对于三级评论，可能没有toggleSpan，只处理repliesDiv
        var repliesDiv = document.getElementById('replies-' + commentId);
        if (repliesDiv) {
            if (repliesDiv.style.display === 'none' || repliesDiv.style.display === '') {
                repliesDiv.style.display = 'block';
            } else {
                repliesDiv.style.display = 'none';
            }
        }
    }
}

// 递归函数，用于构建嵌套评论结构
function buildNestedComments() {
    // 查找所有评论项并处理嵌套结构
    document.querySelectorAll('.comment-item, .comment-reply-item').forEach(function(item) {
        // 为每个评论添加点击展开/收起功能
        const contentDiv = item.querySelector('.comment-content');
        if (contentDiv && !contentDiv.hasAttribute('data-click-handled')) {
            contentDiv.style.cursor = 'pointer';
            contentDiv.setAttribute('data-click-handled', 'true');
            contentDiv.addEventListener('click', function() {
                const parentDiv = this.closest('.comment-item, .comment-reply-item');
                const replyForm = parentDiv.querySelector('.reply-form');
                
                if (replyForm) {
                    if (replyForm.style.display === 'none' || replyForm.style.display === '') {
                        // 隐藏其他回复表单
                        document.querySelectorAll('.reply-form').forEach(function(form) {
                            form.style.display = 'none';
                        });
                        // 显示当前回复表单
                        replyForm.style.display = 'block';
                    } else {
                        replyForm.style.display = 'none';
                    }
                }
            });
        }
    });
}

// 页面加载完成后执行
document.addEventListener('DOMContentLoaded', function() {
    buildNestedComments();
});

// 为所有提交按钮添加事件监听器
document.addEventListener('DOMContentLoaded', function() {
    // 为所有提交按钮添加点击事件
    document.querySelectorAll('.submit-btn').forEach(function(btn) {
        btn.addEventListener('click', function() {
            var form = this.closest('.comment-form');
            var formData = new FormData(form);
            
            fetch('/comment/add', {
                method: 'POST',
                body: formData,
                headers: {
                    'X-Requested-With': 'XMLHttpRequest'
                }
            })
            .then(response => response.json())
            .then(data => {
                if(data.success) {
                    // 重新加载评论或更新页面
                    location.reload();
                } else {
                    alert('评论提交失败：' + (data.message || '未知错误'));
                }
            })
            .catch(error => {
                console.error('Error:', error);
                alert('评论提交失败，请稍后重试');
            });
        });
    });
    
    // 为审核按钮添加事件监听器
    document.querySelectorAll('.approve-btn').forEach(function(btn) {
        btn.addEventListener('click', function(e) {
            e.preventDefault();
            var commentId = this.getAttribute('data-comment-id');
            handleCommentAction(commentId, 'approve');
        });
    });
    
    document.querySelectorAll('.reject-btn').forEach(function(btn) {
        btn.addEventListener('click', function(e) {
            e.preventDefault();
            var commentId = this.getAttribute('data-comment-id');
            handleCommentAction(commentId, 'reject');
        });
    });
});

// 处理评论审核操作
function handleCommentAction(commentId, action) {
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
            location.reload(); // 重新加载页面以显示更新后的评论状态
        } else {
            alert('操作失败：' + (data.message || '未知错误'));
        }
    })
    .catch(error => {
        console.error('Error:', error);
        alert('操作失败，请稍后重试');
    });
}
</script>