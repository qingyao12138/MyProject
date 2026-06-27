<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>

<jsp:include page="common/header.jsp"/>

<div style="max-width: 450px; margin: 40px auto; padding: 0 24px;">
    <div class="card">
        <h1 class="page-title" style="text-align: center; margin-bottom: 8px;">注册账号</h1>
        <p style="text-align: center; color: #64748b; margin-bottom: 32px;">
            请输入以下信息完成注册
        </p>
        
        <c:if test="${errorMsg != null}">
            <div style="background:#fee2e2;color:#b91c1c;padding:12px 16px;border-radius:8px;font-size:14px;margin-bottom:20px;">
                <span><c:out value="${errorMsg}"/></span>
            </div>
        </c:if>
        <c:if test="${successMsg != null}">
            <div style="background:#dcfce7;color:#15803d;padding:12px 16px;border-radius:8px;font-size:14px;margin-bottom:20px;">
                <span><c:out value="${successMsg}"/></span>
            </div>
        </c:if>
        
        <form action="${pageContext.request.contextPath}/register" method="post" enctype="multipart/form-data">
            <div class="form-group">
                <label for="username">用户名</label>
                <input class="form-control" type="text" id="username" name="username" value="${username != null ? username : ''}" placeholder="请输入用户名" required />
            </div>
            <div class="form-group">
                <label for="email">邮箱</label>
                <input class="form-control" type="email" id="email" name="email" value="${email != null ? email : ''}" placeholder="请输入邮箱地址" required />
            </div>
            <div class="form-group">
                <label for="password">密码</label>
                <input class="form-control" type="password" id="password" name="password" placeholder="请输入密码" required />
            </div>
            <div class="form-group">
                <label for="confirmPassword">确认密码</label>
                <input class="form-control" type="password" id="confirmPassword" name="confirmPassword" placeholder="请再次输入密码" required />
            </div>
            <div class="form-group">
                <label for="avatar">头像（可选）</label>
                <input class="form-control" type="file" id="avatar" name="avatar" accept="image/*" />
            </div>
            <div style="margin-top:24px;">
                <button type="submit" class="btn" style="width: 100%;">注册</button>
            </div>
            <div style="margin-top:16px;text-align:center;">
                <a href="${pageContext.request.contextPath}/login" style="font-size:14px;">已有账号？立即登录</a>
            </div>
        </form>
    </div>
</div>

<jsp:include page="common/footer.jsp"/>