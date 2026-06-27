<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">提示</h1>
    <div style="text-align: center; padding: 40px 0;">
        <p style="font-size:16px;color:#64748b;margin-bottom: 24px;">
            <c:choose>
                <c:when test="${message != null}">
                    <span><c:out value="${message}"/></span>
                </c:when>
                <c:otherwise>
                    <span>页面不存在或已被删除</span>
                </c:otherwise>
            </c:choose>
        </p>
        <a href="${pageContext.request.contextPath}/" class="btn">返回首页</a>
    </div>
</div>

<jsp:include page="common/footer.jsp"/>