<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <!-- 动态设置页面标题，如果未指定则默认为'青遥个人博客系统' -->
    <title><c:choose><c:when test="${pageTitle != null}"><c:out value="${pageTitle}"/></c:when><c:otherwise>青遥个人博客系统</c:otherwise></c:choose></title>
    <!-- 引入CSS样式文件 -->
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/style.css">
    <!-- 引入JavaScript文件 -->
    <script src="${pageContext.request.contextPath}/static/js/main.js"></script>
</head>
<body>
<div class="page-wrapper">
    <header class="header">
        <div class="header-content">
            <!-- 网站标题 -->
            <div class="header-title">青遥个人博客系统</div>
            <nav class="header-nav">
                <!-- 首页链接 -->
                <a href="${pageContext.request.contextPath}/" class="nav-link">首页</a>
                
                <!-- 普通用户导航 - 分类 -->
                <c:if test="${sessionScope.currentUser == null or !sessionScope.currentUser.admin}">
                    <span class="nav-category">
                        <!-- 显示前4个分类链接 -->
                        <c:forEach items="${categories}" var="cat" varStatus="iterStat">
                            <c:if test="${iterStat.index < 4}">
                                <a href="${pageContext.request.contextPath}/category/${cat.id}" class="nav-link">
                                    <c:out value="${cat.name}"/>
                                </a>
                            </c:if>
                        </c:forEach>
                           
                        <!-- 如果分类数量超过5个，显示'其他'链接到所有分类页面 -->
                        <c:if test="${categories != null and fn:length(categories) > 5}">
                            <a href="${pageContext.request.contextPath}/category/all" class="nav-link">其他</a>
                        </c:if>
                    </span>
                </c:if>
                
                <!-- 管理员导航 - 管理功能 -->
                <c:if test="${sessionScope.currentUser != null and sessionScope.currentUser.admin}">
                    <span class="admin-nav">
                        <!-- 管理员功能链接 -->
                        <a href="${pageContext.request.contextPath}/admin/articles/manage" class="nav-link">文章管理</a>
                        <a href="${pageContext.request.contextPath}/admin/category/list" class="nav-link">分类管理</a>
                        <a href="${pageContext.request.contextPath}/admin/comment/list" class="nav-link">评论管理</a>
                        <a href="${pageContext.request.contextPath}/admin/user/list" class="nav-link">用户管理</a>
                    </span>
                </c:if>
                
                <!-- 用户头像和下拉菜单 -->
                <div class="user-avatar-container" id="userAvatarContainer">
                    <!-- 如果用户已登录，显示用户头像 -->
                    <c:if test="${sessionScope.currentUser != null}">
                        <img src="${sessionScope.currentUser.avatar}" 
                             alt="用户头像" 
                             class="user-avatar"
                             title="${sessionScope.currentUser.username}"/>
                    </c:if>
                    <!-- 如果用户未登录，显示默认头像 -->
                    <c:if test="${sessionScope.currentUser == null}">
                        <div class="default-avatar"
                             title="未登录">访</div>
                    </c:if>
                     
                    <!-- 用户下拉菜单 -->
                    <div class="dropdown-menu" id="dropdownMenu">
                        <!-- 个人中心链接 -->
                        <a href="${pageContext.request.contextPath}/admin/center">个人中心</a>
                        <!-- 普通用户的文章管理链接 -->
                        <c:if test="${sessionScope.currentUser == null or !sessionScope.currentUser.admin}">
                            <a href="${pageContext.request.contextPath}/admin/article/list">我的文章</a>
                        </c:if>
                        <div class="dropdown-divider"></div>
                        <!-- 根据登录状态显示退出登录或登录链接 -->
                        <c:if test="${sessionScope.currentUser != null}">
                            <a href="${pageContext.request.contextPath}/logout">退出登录</a>
                        </c:if>
                        <c:if test="${sessionScope.currentUser == null}">
                            <a href="${pageContext.request.contextPath}/login">登录</a>
                        </c:if>
                    </div>
                </div>
            </nav>
        </div>
    </header>
    <main class="main-content">

    <!-- 用户头像点击事件处理脚本 -->
    <script>
        document.addEventListener('DOMContentLoaded', function() {
            const container = document.getElementById('userAvatarContainer');
            const dropdown = document.getElementById('dropdownMenu');
            
            if (container && dropdown) {
                container.addEventListener('click', function(event) {
                    event.stopPropagation();
                    // 切换下拉菜单显示状态
                    dropdown.classList.toggle('show');
                });
                
                // 点击页面其他地方隐藏下拉菜单
                document.addEventListener('click', function() {
                    if (dropdown.classList.contains('show')) {
                        dropdown.classList.remove('show');
                    }
                });
                
                // 阻止点击下拉菜单内部时关闭菜单
                dropdown.addEventListener('click', function(event) {
                    event.stopPropagation();
                });
            }
        });
    </script>