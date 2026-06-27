<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">分类：<c:out value="${category.name}"/></h1>
    
    <!-- 分类选择栏 -->
    <div style="margin-bottom: 24px; padding: 16px; background-color: #f1f5f9; border-radius: 8px;">
        <div style="font-weight: 600; margin-bottom: 12px; color: #334155;">选择分类：</div>
        <div>
            <c:forEach items="${categories}" var="cat">
                <a href="${pageContext.request.contextPath}/category/${cat.id}" 
                   style="display: inline-block; margin-right: 12px; margin-bottom: 8px; padding: 6px 12px; background-color: #e2e8f0; border-radius: 999px; text-decoration: none; color: #64748b; font-size: 14px;
                   <c:if test="${cat.id != null and category != null and cat.id == category.id}">background-color: #3b82f6; color: white;</c:if>"
                   >
                    <c:out value="${cat.name}"/>
                </a>
            </c:forEach>
        </div>
    </div>
    
    <!-- 文章列表 -->
    <c:if test="${fn:length(articles) == 0}">
        <div style="text-align: center; color: #94a3b8; padding: 40px 0;">
            该分类下暂无文章。
        </div>
    </c:if>
    
    <c:forEach items="${articles}" var="a">
        <c:if test="${fn:length(articles) > 0}">
            <div class="card">
                <h2 style="font-size: 18px; font-weight: 600; margin-bottom: 12px;">
                    <a href="${pageContext.request.contextPath}/article/${a.id}" style="color: #0f172a;"><c:out value="${a.title}"/></a>
                </h2>
                <div class="card-meta">
                    浏览量：<span><c:out value="${a.viewCount}"/></span> · 创建时间：<fmt:formatDate value="${a.createTime}" pattern="yyyy年MM月dd日 HH:mm"/>
                </div>
                <div style="font-size:15px;color:#64748b;margin-top:8px;line-height: 1.6;">
                    <c:choose>
                        <c:when test="${fn:length(a.content) > 120}">
                            <span><c:out value="${fn:substring(a.content, 0, 120)}"/>...</span>
                        </c:when>
                        <c:otherwise>
                            <span><c:out value="${a.content}"/></span>
                        </c:otherwise>
                    </c:choose>
                </div>
                <div style="margin-top: 16px;">
                    <a href="${pageContext.request.contextPath}/article/${a.id}" class="btn btn-secondary" style="font-size: 13px;">阅读全文</a>
                </div>
            </div>
        </c:if>
    </c:forEach>
</div>

<jsp:include page="common/footer.jsp"/>