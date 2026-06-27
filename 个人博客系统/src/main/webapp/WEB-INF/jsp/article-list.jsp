<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">
        <c:choose>
            <c:when test="${keyword != null}">
                <span><c:out value="搜索结果：${keyword}"/></span>
            </c:when>
            <c:otherwise>
                <span><c:out value="${pageTitle}"/></span>
            </c:otherwise>
        </c:choose>
    </h1>
    <div style="margin-bottom:24px;display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:16px;">
        <div style="display:flex;gap:16px;align-items:center;">
            <!-- 根据页面类型显示不同的导航链接 -->
            <c:if test="${sessionScope.currentUser != null and sessionScope.currentUser.admin and '文章管理' eq pageTitle}">
                <span>
                    <a href="${pageContext.request.contextPath}/admin/articles/manage" class="btn <c:if test="${'文章管理' eq pageTitle}">btn-secondary</c:if>">所有文章</a>
                </span>
            </c:if>
            <c:if test="${sessionScope.currentUser == null or !sessionScope.currentUser.admin or '文章管理' ne pageTitle}">
                <span>
                    <a href="${pageContext.request.contextPath}/admin/article/list" class="btn <c:if test="${'我的文章' eq pageTitle}">btn-secondary</c:if>">我的文章</a>
                </span>
            </c:if>
            <form action="${pageContext.request.contextPath}/search" method="get" class="search-form">
                <input class="form-control" type="text" name="keyword" placeholder="输入关键字搜索文章标题" value="${keyword != null ? keyword : ''}" />
                <button class="btn btn-secondary" type="submit">搜索</button>
            </form>
        </div>
        <!-- 管理员在文章管理页面不显示发布新文章按钮，普通用户在我的文章页面显示 -->
        <c:if test="${sessionScope.currentUser == null or !sessionScope.currentUser.admin or '文章管理' ne pageTitle}">
            <span>
                <a class="btn" href="${pageContext.request.contextPath}/admin/article/edit">发布新文章</a>
            </span>
        </c:if>
    </div>
    <c:if test="${fn:length(articles) == 0}">
        <div style="text-align: center; color: #94a3b8; padding: 40px 0;">
            <span>暂无文章。</span>
        </div>
    </c:if>
    <c:if test="${fn:length(articles) > 0}">
        <table class="table">
            <thead>
            <tr>
                <th>标题</th>
                <th>作者</th>
                <th>隐藏</th>
                <th>浏览量</th>
                <th>创建时间</th>
                <th>操作</th>
            </tr>
            </thead>
            <tbody>
            <c:forEach items="${articles}" var="a">
                <tr <c:if test="${a.isHidden == 1}">class="hidden-article"</c:if>>
                    <td>
                        <a href="${pageContext.request.contextPath}/article/${a.id}" target="_blank"><c:out value="${a.title}"/></a>
                    </td>
                    <td><c:out value="${a.authorName}"/></td>
                    <td>
                        <c:choose>
                            <c:when test="${a.isHidden == 1}">
                                <span style="color: #ef4444; background: #fee2e2; padding: 2px 6px; border-radius: 4px; font-size: 12px;">已隐藏</span>
                            </c:when>
                            <c:otherwise>
                                <span style="color: #10b981; background: #d1fae5; padding: 2px 6px; border-radius: 4px; font-size: 12px;">未隐藏</span>
                            </c:otherwise>
                        </c:choose>
                    </td>
                    <td><c:out value="${a.viewCount}"/></td>
                    <td><fmt:formatDate value="${a.createTime}" pattern="yyyy年MM月dd日 HH:mm"/></td>
                    <td>
                        <!-- 现在所有用户（包括管理员）只能编辑自己的文章 -->
                        <c:if test="${sessionScope.currentUser != null and a.authorId == sessionScope.currentUser.id}">
                            <span>
                                <a href="${pageContext.request.contextPath}/admin/article/edit?id=${a.id}" class="btn btn-secondary" style="padding: 4px 10px; font-size: 13px; margin-right: 8px;">编辑</a>
                            </span>
                        </c:if>
                        <c:if test="${sessionScope.currentUser == null or a.authorId != sessionScope.currentUser.id}">
                            <span>
                                <span class="btn btn-secondary" style="padding: 4px 10px; font-size: 13px; margin-right: 8px; color: #94a3b8; cursor: not-allowed;" title="您无权编辑此文章">编辑</span>
                            </span>
                        </c:if>
                        <!-- 管理员可以隐藏/取消隐藏文章 -->
                        <c:if test="${sessionScope.currentUser != null and sessionScope.currentUser.admin}">
                            <span>
                                <a href="${pageContext.request.contextPath}/admin/article/toggle-hidden/${a.id}" class="btn <c:choose><c:when test="${a.isHidden == 1}">btn-success</c:when><c:otherwise>btn-warning</c:otherwise></c:choose>" style="padding: 4px 10px; font-size: 13px; margin-right: 8px;">
                                    <c:choose>
                                        <c:when test="${a.isHidden == 1}">取消隐藏</c:when>
                                        <c:otherwise>隐藏</c:otherwise>
                                    </c:choose>
                                </a>
                            </span>
                        </c:if>
                        <!-- 现在所有用户（包括管理员）只能删除自己的文章 -->
                        <c:if test="${sessionScope.currentUser != null and a.authorId == sessionScope.currentUser.id}">
                            <span>
                                <a href="${pageContext.request.contextPath}/admin/article/delete/${a.id}"
                                   onclick="return confirm('确定要删除这篇文章吗？');" class="btn btn-danger" style="padding: 4px 10px; font-size: 13px;">删除</a>
                            </span>
                        </c:if>
                        <c:if test="${sessionScope.currentUser == null or a.authorId != sessionScope.currentUser.id}">
                            <span>
                                <span class="btn btn-danger" style="padding: 4px 10px; font-size: 13px; color: #94a3b8; cursor: not-allowed;" title="您无权删除此文章">删除</span>
                            </span>
                        </c:if>
                    </td>
                </tr>
            </c:forEach>
            </tbody>
        </table>
    </c:if>
</div>

<jsp:include page="common/footer.jsp"/>