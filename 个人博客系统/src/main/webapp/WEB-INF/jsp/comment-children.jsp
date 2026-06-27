<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<c:forEach items="${comments}" var="reply">
    <c:if test="${reply.parentId != null and reply.parentId == param.parentId}">
        <div class="comment-reply-item comment-level-${param.level % 5}">
            <!-- 回复元信息（昵称、时间、状态） -->
            <div class="comment-meta">
                <span><c:out value="${reply.nickname}"/></span> · <fmt:formatDate value="${reply.createTime}" pattern="yyyy年MM月dd日 HH:mm"/>
                <!-- 显示回复评论状态 -->
                <c:if test="${reply.status == 'PENDING'}">
                    <span class="comment-status pending">待审核</span>
                </c:if>
                <c:if test="${reply.status == 'REJECTED'}">
                    <span class="comment-status rejected">已拒绝</span>
                </c:if>
                <c:if test="${reply.status == 'APPROVED'}">
                    <span class="comment-status approved">已通过</span>
                </c:if>
            </div>
            <!-- 回复内容 -->
            <div class="comment-content"><c:out value="${reply.content}"/></div>
            <!-- 回复操作按钮 -->
            <div class="comment-actions">
                <!-- 管理员可以审核回复 -->
                <c:if test="${sessionScope.currentUser != null and sessionScope.currentUser.admin and reply.status == 'PENDING'}">
                    <a href="#" class="btn approve-btn" data-comment-id="${reply.id}">通过</a>
                    <a href="#" class="btn btn-secondary reject-btn" data-comment-id="${reply.id}">拒绝</a>
                </c:if>
                <c:if test="${sessionScope.currentUser != null}">
                    <a href="#" class="btn btn-secondary" onclick="showReplyForm(${reply.id}); return false;">回复</a>
                </c:if>
            </div>
            <!-- 回复的回复表单 -->
            <c:if test="${sessionScope.currentUser != null}">
                <div id="reply-form-${reply.id}" class="reply-form" style="margin-top: 16px; display: none;">
                    <form class="comment-form" articleId="${article.id}" parentId="${reply.id}" nickname="${sessionScope.currentUser.username}">
                        <input type="hidden" name="articleId" value="${article.id}"/>
                        <input type="hidden" name="parentId" value="${reply.id}"/>
                        <input type="hidden" name="nickname" value="${sessionScope.currentUser.username}"/>
                        <div class="form-group">
                            <label>回复内容</label>
                            <textarea name="content" class="form-control" placeholder="回复..." required></textarea>
                        </div>
                        <button type="button" class="btn submit-btn" style="font-size: 13px;" onclick="submitComment(this, ${reply.id});">发表回复</button>
                        <button type="button" class="btn btn-secondary" style="font-size: 13px;" onclick="hideReplyForm(${reply.id});">取消</button>
                    </form>
                </div>
            </c:if>
            
            <!-- 递归显示更深层级的回复，限制最大层级为10 -->
            <c:if test="${param.level < 10}">
                <jsp:include page="comment-children.jsp">
                    <jsp:param name="comments" value="${comments}"/>
                    <jsp:param name="parentId" value="${reply.id}"/>
                    <jsp:param name="level" value="${param.level + 1}"/>
                </jsp:include>
            </c:if>
        </div>
    </c:if>
</c:forEach>