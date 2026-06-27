<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">所有分类</h1>
    
    <div style="display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 20px;">
        <c:forEach items="${categories}" var="cat">
            <div style="background: #f8fafc; border-radius: 8px; padding: 20px; text-align: center; border: 1px solid #e2e8f0;">
                <a href="${pageContext.request.contextPath}/category/${cat.id}" 
                   style="font-size: 16px; font-weight: bold; text-decoration: none; color: #3b82f6;">
                    <c:out value="${cat.name}"/>
                </a>
                <div style="font-size: 13px; color: #94a3b8; margin-top: 8px;">
                    <c:choose>
                        <c:when test="${cat.description != null and cat.description != ''}">
                            <c:out value="${cat.description}"/>
                        </c:when>
                        <c:otherwise>
                            暂无描述
                        </c:otherwise>
                    </c:choose>
                </div>
            </div>
        </c:forEach>
    </div>
</div>

<jsp:include page="common/footer.jsp"/>