<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<jsp:include page="common/header.jsp"/>

<div class="card">
    <h1 class="page-title">分类管理</h1>
    <form action="${pageContext.request.contextPath}/admin/category/save" method="post"
          style="margin-bottom:24px;display:flex;gap:16px;align-items:flex-end;flex-wrap: wrap;">
        <div class="form-group" style="flex:1;min-width:200px;">
            <label for="name">分类名称</label>
            <input class="form-control" type="text" id="name" name="name" required />
        </div>
        <div class="form-group" style="flex:2;min-width:300px;">
            <label for="description">描述</label>
            <input class="form-control" type="text" id="description" name="description" />
        </div>
        <div style="margin-bottom: 8px;">
            <button type="submit" class="btn">新增分类</button>
        </div>
    </form>

    <table class="table">
        <thead>
        <tr>
            <th>名称</th>
            <th>描述</th>
            <th>创建时间</th>
            <th>操作</th>
        </tr>
        </thead>
        <tbody>
        <c:forEach items="${categories}" var="c">
            <tr>
                <td><c:out value="${c.name}"/></td>
                <td><c:out value="${c.description}"/></td>
                <td><fmt:formatDate value="${c.createTime}" pattern="yyyy年MM月dd日 HH:mm"/></td>
                <td>
                    <a href="${pageContext.request.contextPath}/admin/category/delete/${c.id}"
                       onclick="return confirm('确定要删除该分类吗？');" class="btn btn-danger" style="padding: 4px 10px; font-size: 13px;">删除</a>
                </td>
            </tr>
        </c:forEach>
        </tbody>
    </table>
</div>

<jsp:include page="common/footer.jsp"/>