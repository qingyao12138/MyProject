<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<!-- 搜索和页面标题区域 -->
<div class="card">
    <h1 class="page-title">
        <c:choose>
            <c:when test="${keyword != null}">
                <span>搜索结果：<c:out value="${keyword}"/></span>
            </c:when>
            <c:otherwise>
                <span>欢迎来到青遥个人博客系统</span>
            </c:otherwise>
        </c:choose>
    </h1>
    <!-- 首页介绍文字（仅在非搜索页面显示） -->
    <c:if test="${keyword == null}">
        <p style="color: #64748b; margin-bottom: 24px; font-size: 16px;">
            这里可以查看最新文章，也可以通过顶部导航进入后台管理文章、分类、标签以及评论。
        </p>
    </c:if>
    <!-- 搜索表单 -->
    <form action="${pageContext.request.contextPath}/search" method="get" class="search-form">
        <input class="form-control" type="text" name="keyword" placeholder="输入关键字搜索文章标题（模糊查询）" value="${keyword != null ? keyword : ''}" />
        <button type="submit" class="btn btn-secondary">搜索</button>
    </form>
</div>

<!-- 当没有文章时显示的提示信息 -->
<c:if test="${articles != null and fn:length(articles) == 0}">
    <div class="card">
        <p style="text-align: center; color: #94a3b8; padding: 40px 0;">
            <c:choose>
                <c:when test="${keyword != null}">没有找到与"<c:out value="${keyword}"/>"相关的文章。</c:when>
                <c:otherwise>还没有任何文章，赶紧去后台发布一篇吧～</c:otherwise>
            </c:choose>
        </p>
    </div>
</c:if>

<!-- 文章列表区域 -->
<c:forEach items="${articles}" var="a">
    <c:if test="${articles != null and fn:length(articles) > 0}">
        <div class="card">
            <!-- 文章标题 -->
            <h2 style="font-size: 20px; font-weight: 600; margin-bottom: 12px;">
                <a href="${pageContext.request.contextPath}/article/${a.id}" style="color: #0f172a;"><c:out value="${a.title}"/></a>
            </h2>
            <!-- 文章元信息（浏览量和创建时间） -->
            <div class="card-meta">
                浏览量：<c:out value="${a.viewCount}"/> · 创建时间：<fmt:formatDate value="${a.createTime}" pattern="yyyy年MM月dd日 HH:mm"/>
            </div>
            <!-- 文章摘要（截取前120个字符） -->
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
            <!-- 阅读全文按钮 -->
            <div style="margin-top: 16px;">
                <a href="${pageContext.request.contextPath}/article/${a.id}" class="btn btn-secondary" style="font-size: 13px;">阅读全文</a>
            </div>
        </div>
    </c:if>
</c:forEach>

<jsp:include page="common/footer.jsp"/>