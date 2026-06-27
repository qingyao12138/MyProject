<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>编辑用户信息 - 无人机货物运送系统</title>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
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

        /* 噪点背景层 */
        body::before, body::after {
            content: "";
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            pointer-events: none;
            z-index: 0;
        }

        body::before {
            background-image: radial-gradient(circle at 25% 40%, rgba(0, 0, 0, 0.02) 1px, transparent 1px),
            radial-gradient(circle at 75% 85%, rgba(0, 0, 0, 0.015) 1px, transparent 1px);
            background-size: 40px 40px, 35px 35px;
        }

        body::after {
            background-image: radial-gradient(circle, rgba(0, 0, 0, 0.008) 0.8px, transparent 0.8px);
            background-size: 22px 22px;
        }

        .header, .container {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 - 蓝色渐变 */
        .header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 0 40px;
            height: 68px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            border-bottom: 1px solid rgba(255, 255, 255, 0.2);
            position: sticky;
            top: 0;
            z-index: 50;
        }
        .header h2 {
            font-weight: 600;
            font-size: 18px;
        }
        /* 主容器 */
        .container {
            width: 750px;
            margin: 32px auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 40px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        /* 页面标题 */
        .page-title {
            font-size: 20px;
            color: #1d1d1f;
            font-weight: 600;
            margin-bottom: 32px;
            display: flex;
            align-items: center;
            padding-bottom: 16px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }

        .page-title i {
            color: #3b82f6;
            margin-right: 10px;
            font-size: 24px;
        }
        /* 提示信息 */
        .msg-box {
            margin-bottom: 24px;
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
        /* 表单样式 */
        .form-group {
            margin-bottom: 24px;
        }
        .form-label {
            display: block;
            margin-bottom: 10px;
            color: #1d1d1f;
            font-size: 14px;
            font-weight: 600;
            display: flex;
            align-items: center;
        }

        .form-label i {
            color: #3b82f6;
            margin-right: 8px;
            font-size: 16px;
        }

        .form-control {
            width: 100%;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.9);
        }

        .form-control:disabled {
            background: rgba(245, 245, 247, 0.5);
            color: #86868b;
            cursor: not-allowed;
        }

        .form-control:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }
        /* 下拉框样式优化 */
        select.form-control {
            appearance: none;
            background-image: url("data:image/svg+xml;charset=UTF-8,%3csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%233b82f6' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3e%3cpolyline points='6 9 12 15 18 9'%3e%3c/polyline%3e%3c/svg%3e");
            background-repeat: no-repeat;
            background-position: right 15px center;
            background-size: 16px;
            padding-right: 40px;
        }
        /* 按钮组 */
        .btn-group {
            display: flex;
            gap: 15px;
            margin-top: 12px;
            justify-content: center;
        }
        /* 按钮样式 */
        .btn-submit {
            flex: 0 0 auto;
            width: 180px;
            padding: 12px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 15px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 8px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .btn-submit:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        /* 返回按钮样式 */
        .back-btn {
            width: 180px;
            padding: 12px;
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
            text-decoration: none;
            border-radius: 36px;
            font-size: 15px;
            font-weight: 500;
            transition: all 0.2s;
            border: 2px solid rgba(233, 233, 239, 0.6);
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 8px;
            cursor: pointer;
        }

        .back-btn:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
            transform: translateY(-2px);
        }
    </style>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<!-- 顶部导航 -->
<div class="header">
    <h2><i class="fas fa-shield-alt"></i> 无人机货物运送系统 - 用户管理</h2>
</div>

<div class="container">
    <div class="page-title">
        <i class="fas fa-user-edit"></i> 编辑用户信息
    </div>

    <%-- 提示信息 --%>
    <c:if test="${not empty msg}">
        <div class="msg-box msg">
            <i class="fa fa-exclamation-circle"></i> ${msg}
        </div>
    </c:if>
    <c:if test="${not empty successMsg}">
        <div class="msg-box success-msg">
            <i class="fa fa-check-circle"></i> ${successMsg}
        </div>
    </c:if>

    <form action="${pageContext.request.contextPath}/admin/editUser" method="post">
        <input type="hidden" name="id" value="${user.id}">

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-user"></i> 用户名
            </label>
            <input type="text" class="form-control" value="${user.username}" disabled>
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-phone"></i> 手机号
            </label>
            <input type="text" class="form-control" name="phone" value="${user.phone}" required>
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-map-marker"></i> 地址
            </label>
            <input type="text" class="form-control" name="address" value="${user.address}">
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-id-card-o"></i> 角色
            </label>
            <select class="form-control" name="roleId" required>
                <option value="1" ${user.roleId == 1 ? 'selected' : ''}>普通用户</option>
                <option value="2" ${user.roleId == 2 ? 'selected' : ''}>管理员</option>
            </select>
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-toggle-on"></i> 状态
            </label>
            <select class="form-control" name="status" required>
                <option value="1" ${user.status == 1 ? 'selected' : ''}>启用</option>
                <option value="0" ${user.status == 0 ? 'selected' : ''}>禁用</option>
            </select>
        </div>

        <div class="btn-group">
            <button type="submit" class="btn-submit">
                <i class="fa fa-save"></i> 保存修改
            </button>
            <a href="${pageContext.request.contextPath}/admin/allUsers" class="back-btn">
                <i class="fa fa-arrow-left"></i> 返回首页
            </a>
        </div>
    </form>
</div>
</body>
</html>