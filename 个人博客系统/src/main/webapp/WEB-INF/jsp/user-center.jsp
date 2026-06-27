<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">个人中心</h1>
    <c:if test="${user == null}">
        <div style="text-align: center; color: #94a3b8; padding: 40px 0;">
            未登录，请先<a href="${pageContext.request.contextPath}/login" class="btn btn-secondary">登录</a>。
        </div>
    </c:if>
    <c:if test="${user != null}">
        <div style="font-size:15px; background: #f8fafc; padding: 20px; border-radius: 8px; margin-bottom: 24px;">
            <div style="margin-bottom: 12px;"><strong>用户名：</strong><span><c:out value="${user.username}"/></span></div>
            <div style="margin-bottom: 12px;"><strong>邮箱：</strong><span><c:out value="${user.email}"/></span></div>
            <div><strong>创建时间：</strong><fmt:formatDate value="${user.createTime}" pattern="yyyy年MM月dd日 HH:mm"/></div>
        </div>
        <div style="display: flex; gap: 12px; flex-wrap: wrap;">
            <c:if test="${sessionScope.currentUser == null or !sessionScope.currentUser.admin}">
                <a class="btn" href="${pageContext.request.contextPath}/admin/article/list}">我的文章</a>
            </c:if>
            <button class="btn btn-danger" onclick="confirmDelete()">注销账号</button>
        </div>
    </c:if>
</div>

<script>
    function confirmDelete() {
        if (confirm("确定要注销账号吗？此操作不可恢复！")) {
            // 发送删除请求
            window.location.href = "/admin/user/delete";
        }
    }
</script>

<jsp:include page="common/footer.jsp"/>