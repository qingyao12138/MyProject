<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<%-- 显示单个嵌套评论及其子评论 --%>
<div class="comment-reply-item" style="border-left: 2px solid #e2e8f0; padding-left: 16px; margin-top: 12px; margin-left: 30px;">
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
            <!-- 检查此回复是否有子回复 -->
            <c:if test="${hasReplies != null and hasReplies[comment.id] != null and hasReplies[comment.id] == true}">
                <button type="button" class="btn btn-secondary toggle-replies-btn" 
                        data-comment-id="${comment.id}" style="padding: 4px 10px; font-size: 13px; margin-right: 8px;">
                    <span class="toggle-text">展开回复</span>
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
    
    <!-- 递归显示更深层级的回复 -->
    <c:if test="${comment.children != null and fn:length(comment.children) > 0}">
        <div class="comment-replies" data-parent-id="${comment.id}" style="display: none;">
            <c:forEach items="${comment.children}" var="child">
                <c:set var="comment" value="${child}" scope="request"/>
                <jsp:include page="comment-children-fragment.jsp"/>
            </c:forEach>
        </div>
    </c:if>
</div>