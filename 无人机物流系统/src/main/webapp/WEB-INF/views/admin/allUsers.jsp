<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>所有用户管理 - 无人机货物运送系统</title>
    <%@ include file="/WEB-INF/views/common/header.jsp" %>
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            line-height: 1.5;
            min-height: 100vh;
            position: relative;
            background: #f5f5f7;
        }

        /* 所有主要内容在噪点之上 */
        .header, .container {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 - 淡蓝色渐变 */
        .header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            padding: 0 40px;
            height: 68px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            border-bottom: 1px solid rgba(255, 255, 255, 0.2);
            position: sticky;
            top: 0;
            z-index: 50;
        }

        .header .logo {
            font-size: 18px;
            font-weight: 600;
            color: white;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .header .logo i {
            font-size: 20px;
            color: white;
        }

        .header .back-nav {
            display: flex;
            align-items: center;
            gap: 8px;
            padding: 6px 16px;
            background: rgba(255, 255, 255, 0.2);
            color: white;
            text-decoration: none;
            border-radius: 30px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
        }

        .header .back-nav:hover {
            background: rgba(255, 255, 255, 0.3);
            color: white;
        }

        /* 噪点背景层 */
        body::before {
            content: "";
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            pointer-events: none;
            z-index: 0;
            background-image: radial-gradient(circle at 25% 40%, rgba(0, 0, 0, 0.02) 1px, transparent 1px),
            radial-gradient(circle at 75% 85%, rgba(0, 0, 0, 0.015) 1px, transparent 1px),
            radial-gradient(circle at 10% 70%, rgba(0, 0, 0, 0.01) 1px, transparent 1px),
            radial-gradient(circle at 92% 30%, rgba(0, 0, 0, 0.02) 1px, transparent 1px);
            background-size: 40px 40px, 35px 35px, 45px 45px, 50px 50px;
            background-repeat: repeat;
        }

        body::after {
            content: "";
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            pointer-events: none;
            z-index: 0;
            background-image: radial-gradient(circle, rgba(0, 0, 0, 0.008) 0.8px, transparent 0.8px);
            background-size: 22px 22px;
            background-repeat: repeat;
        }

        /* 主容器 */
        .container {
            max-width: 1400px;
            margin: 32px auto;
            padding: 0 32px;
        }

        /* 页面标题 */
        .page-title {
            font-size: 24px;
            color: #1d1d1f;
            font-weight: 600;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .page-title i {
            color: #3b82f6;
            font-size: 26px;
        }
        /* 提示信息 */
        .msg-box {
            margin-bottom: 16px;
            padding: 14px 20px;
            border-radius: 16px;
            font-size: 14px;
            font-weight: 500;
            display: flex;
            align-items: center;
            gap: 10px;
            border: 1px solid;
        }

        .msg {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            border-color: rgba(233, 30, 99, 0.2);
        }

        .success-msg {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            border-color: rgba(76, 175, 80, 0.2);
        }
        /* 搜索栏样式 */
        .search-bar {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            padding: 24px 28px;
            border-radius: 24px;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            gap: 16px;
            flex-wrap: wrap;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .search-bar form {
            display: flex;
            align-items: center;
            gap: 16px;
            width: 100%;
            flex-wrap: wrap;
        }

        .search-bar select, .search-bar input {
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            background: rgba(255, 255, 255, 0.9);
            transition: all 0.2s;
        }

        .search-bar select:focus, .search-bar input:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .search-bar button {
            padding: 12px 24px;
            border: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 8px;
            min-width: 100px;
            justify-content: center;
        }

        .btn-search {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .btn-search:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .btn-reset {
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
        }

        .btn-reset:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
        }
        /* 表格样式 */
        .user-table {
            width: 100%;
            border-collapse: collapse;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            overflow: hidden;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .user-table th {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 16px 20px;
            text-align: left;
            font-weight: 600;
            font-size: 14px;
            white-space: nowrap;
        }

        .user-table td {
            padding: 18px 20px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
            font-size: 14px;
            color: #1d1d1f;
            vertical-align: middle;
            white-space: nowrap;
        }

        .user-table tbody tr:nth-child(even) {
            background-color: rgba(245, 245, 247, 0.5);
        }

        .user-table tr {
            transition: all 0.2s ease;
        }

        .user-table tr:hover {
            background-color: rgba(245, 245, 247, 0.8);
        }

        .user-table tbody tr:last-child td {
            border-bottom: none;
        }
        /* 状态标签样式 */
        .role-tag, .status-tag {
            display: inline-block;
            padding: 6px 14px;
            border-radius: 30px;
            font-size: 13px;
            font-weight: 500;
        }

        .role-tag {
            background: rgba(59, 130, 246, 0.15);
            color: #3b82f6;
        }

        .status-tag.enable {
            background: rgba(76, 175, 80, 0.15);
            color: #4caf50;
        }

        .status-tag.disable {
            background: rgba(244, 67, 54, 0.15);
            color: #f44336;
        }
        /* 操作按钮样式 */
        .btn-edit, .btn-delete {
            display: inline-block;
            padding: 8px 16px;
            border-radius: 36px;
            font-size: 13px;
            font-weight: 500;
            text-decoration: none;
            transition: all 0.2s ease;
            margin-right: 8px;
            border: none;
            cursor: pointer;
            color: white;
        }

        .btn-edit {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .btn-delete {
            background: linear-gradient(135deg, #ef4444 0%, #f87171 100%);
            box-shadow: 0 2px 8px rgba(239, 68, 68, 0.2);
        }

        .btn-edit:hover, .btn-delete:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
        }

        .btn-edit:active, .btn-delete:active {
            transform: translateY(0);
        }
        /* 空数据提示 */
        .empty-tip {
            text-align: center;
            padding: 60px 20px;
            color: #86868b;
            font-size: 15px;
        }

        .empty-tip i {
            font-size: 48px;
            margin-bottom: 16px;
            display: block;
            color: #a1a1a6;
        }

        /* 返回按钮 */
        .back-btn {
            display: inline-block;
            margin-top: 24px;
            padding: 12px 24px;
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
            text-decoration: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            border: 2px solid rgba(233, 233, 239, 0.6);
        }

        .back-btn:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
            transform: translateY(-2px);
        }
        /* 响应式适配 */
        @media (max-width: 768px) {
            .container {
                width: 98%;
                margin: 20px auto;
            }
            .search-bar {
                padding: 20px;
            }
            .search-bar form {
                flex-direction: column;
                align-items: stretch;
            }
            .search-bar select, .search-bar input {
                min-width: 100%;
            }
            .user-table td, .user-table th {
                padding: 12px 10px;
                font-size: 13px;
            }
            .btn-edit, .btn-delete {
                padding: 6px 10px;
                margin-bottom: 5px;
                display: block;
                width: 100%;
                text-align: center;
                margin-right: 0;
            }
        }
    </style>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<!-- 统一顶部导航 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <a href="${pageContext.request.contextPath}/admin/index" class="back-nav">
        <i class="fas fa-arrow-left"></i> 返回首页
    </a>
</div>
<%-- 顶部导航栏由 header.jsp 统一提供 --%>

<div class="container">
    <div class="page-title">
        <i class="fas fa-users"></i> 所有用户管理
    </div>

    <%-- 提示信息 --%>
    <c:if test="${not empty msg}">
        <div class="msg-box msg">
            <i class="fas fa-exclamation-circle"></i> ${msg}
        </div>
    </c:if>
    <c:if test="${not empty successMsg}">
        <div class="msg-box success-msg">
            <i class="fas fa-check-circle"></i> ${successMsg}
        </div>
    </c:if>

    <%-- 搜索和筛选栏 --%>
    <div class="search-bar">
        <form action="${pageContext.request.contextPath}/admin/allUsers" method="get">
            <select name="roleId">
                <option value="">全部角色</option>
                <option value="1" ${selectedRoleId == 1 ? 'selected' : ''}>普通用户</option>
                <option value="2" ${selectedRoleId == 2 ? 'selected' : ''}>管理员用户</option>
            </select>
            <input type="text" name="keyword" placeholder="用户名/手机号/地址模糊搜索" value="${keyword}">
            <button type="submit" class="btn-search">
                <i class="fas fa-search"></i> 搜索
            </button>
            <button type="button" class="btn-reset" onclick="window.location.href='${pageContext.request.contextPath}/admin/allUsers'">
                <i class="fas fa-redo"></i> 重置
            </button>
        </form>
    </div>

    <%-- 用户列表 --%>
    <table class="user-table">
        <thead>
        <tr>
            <th>ID</th>
            <th>用户名</th>
            <th>手机号</th>
            <th>地址</th>
            <th>角色</th>
            <th>状态</th>
            <th>操作</th>
        </tr>
        </thead>
        <tbody>
        <c:forEach items="${users}" var="user">
            <tr>
                <td>${user.id}</td>
                <td>${user.username}</td>
                <td>${user.phone}</td>
                <td>${user.address}</td>
                <td>
                    <span class="role-tag">${user.roleId == 1 ? '普通用户' : '管理员'}</span>
                </td>
                <td>
                        <span class="status-tag ${user.status == 1 ? 'enable' : 'disable'}">
                                ${user.status == 1 ? '启用' : '禁用'}
                        </span>
                </td>
                <td>
                    <a href="${pageContext.request.contextPath}/admin/toEditUser/${user.id}" class="btn-edit">
                        <i class="fas fa-edit"></i> 编辑
                    </a>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty users}">
            <tr>
                <td colspan="7" class="empty-tip">
                    <i class="fa fa-folder-open-o"></i>
                    <br>暂无用户数据
                    <br>请调整搜索条件或添加新用户
                </td>
            </tr>
        </c:if>
        </tbody>
    </table>

    <%--    <!-- 返回按钮 -->--%>
    <%--    <a href="${pageContext.request.contextPath}/admin/index" class="back-btn">--%>
    <%--        <i class="fa fa-arrow-left"></i> 返回首页--%>
    <%--    </a>--%>
</div>
</body>
</html>