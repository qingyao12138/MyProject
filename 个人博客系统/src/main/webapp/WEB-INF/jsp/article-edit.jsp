<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">
        <c:choose>
            <c:when test="${article.id != null}">编辑文章</c:when>
            <c:otherwise>发布文章</c:otherwise>
        </c:choose>
    </h1>
    <form action="${pageContext.request.contextPath}/admin/article/save" method="post">
        <input type="hidden" name="id" value="${article.id}"/>
        <div class="form-group">
            <label for="title">标题</label>
            <input class="form-control" type="text" id="title" name="title" value="<c:out value="${article.title}"/>" required />
        </div>
        <div class="form-group">
            <label for="categoryId">分类</label>
            <select class="form-control" id="categoryId" name="categoryId">
                <option value="">请选择分类</option>
                <c:forEach items="${categories}" var="c">
                    <option value="${c.id}" <c:if test="${article.categoryId == c.id}">selected</c:if>>
                        <c:out value="${c.name}"/>
                    </option>
                </c:forEach>
            </select>
        </div>

        <div class="form-group">
            <label for="content">文章内容</label>
            <textarea id="content" name="content" class="form-control"><c:out value="${article.content}"/></textarea>
        </div>
        <input type="hidden" name="articleStatus" id="articleStatus" value="PUBLISHED" />
        <div style="display: flex; gap: 12px; margin-top: 24px;">
            <button type="submit" class="btn">发布文章</button>
            <a class="btn btn-outline" href="${pageContext.request.contextPath}/admin/article/list">返回列表</a>
        </div>
    </form>
</div>

<jsp:include page="common/footer.jsp"/>