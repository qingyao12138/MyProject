<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">用户管理</h1>
    
    <c:if test="${errorMsg != null}">
        <div style="background:#fee2e2;color:#b91c1c;padding:12px 16px;border-radius:8px;font-size:14px;margin-bottom:20px;">
            <span><c:out value="${errorMsg}"/></span>
        </div>
    </c:if>
    
    <c:if test="${fn:length(users) == 0}">
        <div style="text-align: center; color: #94a3b8; padding: 40px 0;">
            暂无用户。
        </div>
    </c:if>
    
    <c:if test="${fn:length(users) > 0}">
        <table class="table">
            <thead>
            <tr>
                <th>ID</th>
                <th>用户名</th>
                <th>邮箱</th>
                <th>注册时间</th>
                <th>操作</th>
            </tr>
            </thead>
            <tbody>
            <c:forEach items="${users}" var="u">
                <tr>
                    <td><c:out value="${u.id}"/></td>
                    <td>
                        <span><c:out value="${u.username}"/></span>
                        <c:if test="${u.admin}">
                            <span style="background:#dcfce7;color:#15803d;padding:2px 6px;border-radius:4px;font-size:12px;margin-left:8px;">管理员</span>
                        </c:if>
                    </td>
                    <td><c:out value="${u.email}"/></td>
                    <td><fmt:formatDate value="${u.createTime}" pattern="yyyy年MM月dd日 HH:mm"/></td>
                    <td>
                        <!-- 管理员不能删除自己 -->
                        <c:if test="${sessionScope.currentUser != null and sessionScope.currentUser.id != u.id}">
                            <a href="${pageContext.request.contextPath}/admin/user/delete/${u.id}"
                               onclick="return confirm('确定要删除该用户吗？此操作不可恢复！');" 
                               class="btn btn-danger" style="padding: 4px 10px; font-size: 13px;">删除</a>
                        </c:if>
                        <c:if test="${sessionScope.currentUser == null or sessionScope.currentUser.id == u.id}">
                            <span style="color: #94a3b8; font-size: 13px;">-</span>
                        </c:if>
                    </td>
                </tr>
            </c:forEach>
            </tbody>
        </table>
    </c:if>
</div>

<jsp:include page="common/footer.jsp"/>