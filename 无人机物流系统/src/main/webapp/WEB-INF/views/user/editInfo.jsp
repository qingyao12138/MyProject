<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>修改个人信息 - 无人机货物运送系统</title>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
    <style>
        * {
            margin: 0;
            padding: 0;
            box-sizing: border-box;
        }

        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            line-height: 1.5;
            min-height: 100vh;
            position: relative;
            background: #f5f5f7;
            padding: 0;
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

        /* 内容在噪点之上 */
        .edit-box, .header {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 */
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

        .logo {
            font-size: 18px;
            font-weight: 600;
            color: white;
        }

        .logo i {
            color: white;
            margin-right: 8px;
            font-size: 20px;
        }

        .user-area {
            display: flex;
            align-items: center;
            gap: 24px;
            font-size: 15px;
        }

        .username {
            color: rgba(255, 255, 255, 0.95);
        }

        .logout-btn {
            color: rgba(255, 255, 255, 0.95);
            text-decoration: none;
            padding: 6px 16px;
            border-radius: 30px;
            transition: all 0.2s;
            font-size: 14px;
            background: rgba(255, 255, 255, 0.2);
        }

        .logout-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            color: white;
        }

        .edit-box {
            max-width: 600px;
            margin: 32px auto;
            padding: 0 32px;
        }

        .edit-card {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 40px;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .edit-card h2 {
            color: #1d1d1f;
            text-align: center;
            margin-bottom: 32px;
            font-size: 24px;
            font-weight: 600;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
        }

        .edit-card h2 i {
            color: #3b82f6;
            font-size: 26px;
        }

        .form-item {
            margin: 24px 0;
            display: flex;
            align-items: center;
            gap: 15px;
        }

        .form-item label {
            font-weight: 500;
            width: 100px;
            color: #6c6c70;
            font-size: 14px;
            text-align: left;
        }

        /* 只读用户名样式 */
        .readonly-value {
            color: #1d1d1f;
            font-size: 14px;
            padding: 12px 16px;
            background: rgba(245, 245, 247, 0.9);
            border-radius: 12px;
            flex: 1;
        }

        /* 输入框通用样式 */
        input[type="text"], input[type="password"] {
            flex: 1;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.9);
        }

        input[type="text"]:focus, input[type="password"]:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        /* 保存修改按钮 */
        .save-btn {
            width: 100%;
            padding: 14px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
            margin-top: 12px;
        }

        .save-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        /* 返回首页链接 */
        .back-link {
            margin-top: 24px;
            text-align: center;
        }

        .back-link a {
            color: #3b82f6;
            text-decoration: none;
            font-size: 14px;
            font-weight: 500;
            display: inline-flex;
            align-items: center;
            gap: 6px;
            padding: 10px 24px;
            border-radius: 36px;
            border: 2px solid rgba(59, 130, 246, 0.3);
            background: rgba(255, 255, 255, 0.9);
            transition: all 0.2s;
        }

        .back-link a:hover {
            color: white;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            border-color: #3b82f6;
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }

        /* 提示信息样式 */
        .success {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            padding: 14px;
            border-radius: 16px;
            margin-top: 16px;
            text-align: center;
            font-size: 14px;
            border: 1px solid rgba(76, 175, 80, 0.2);
            display: ${empty successMsg ? 'none' : 'block'};
        }

        .error {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            padding: 14px;
            border-radius: 16px;
            margin-top: 16px;
            text-align: center;
            font-size: 14px;
            border: 1px solid rgba(233, 30, 99, 0.2);
            display: ${empty msg ? 'none' : 'block'};
        }
    </style>
</head>
<body>
<!-- 顶部导航 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <div class="user-area">
        <span class="username">${loginUser.username}</span>
        <a href="${pageContext.request.contextPath}/logout" class="logout-btn">退出登录</a>
    </div>
</div>

<div class="edit-box">
    <div class="edit-card">
        <h2>
            <i class="fas fa-user-cog"></i> 修改个人信息
        </h2>
    <form action="${pageContext.request.contextPath}/user/editInfo" method="post" id="editForm">
        <!-- 用户名：只读 -->
        <div class="form-item">
            <label>用户名:</label>
            <span class="readonly-value">${user.username}（不可修改）</span>
        </div>
        <!-- 手机号：可编辑，回显当前值 -->
        <div class="form-item">
            <label>手机号:</label>
            <input type="text" name="phone" id="phone" value="${user.phone}" placeholder="请输入11位手机号">
        </div>
        <!-- 新增：原密码 -->
        <div class="form-item">
            <label>原密码:</label>
            <input type="password" name="oldPwd" id="oldPwd" placeholder="请输入原密码">
        </div>
        <!-- 新增：新密码 -->
        <div class="form-item">
            <label>新密码:</label>
            <input type="password" name="newPwd" id="newPwd" placeholder="请输入新密码（不少于6位）">
        </div>
        <!-- 新增：确认新密码 -->
        <div class="form-item">
            <label>确认密码:</label>
            <input type="password" name="confirmPwd" id="confirmPwd" placeholder="请再次输入新密码">
        </div>
        <!-- 保存修改按钮 -->
        <button type="submit" class="save-btn">保存修改</button>
    </form>

    <!-- 提示信息 -->
    <div class="success" id="successMsg">${successMsg}</div>
    <div class="error" id="errorMsg">${msg}</div>

        <!-- 返回用户首页链接 -->
        <div class="back-link">
            <a href="${pageContext.request.contextPath}/user/index">
                <i class="fas fa-arrow-left"></i> 返回用户首页
            </a>
        </div>
    </div>
</div>

<!-- 引入字体图标 -->
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">

<!-- 前端校验 + 修复后的自动跳转逻辑 -->
<script>
    // 表单提交前校验
    document.getElementById('editForm').addEventListener('submit', function(e) {
        const phone = document.getElementById('phone').value.trim();
        const oldPwd = document.getElementById('oldPwd').value;
        const newPwd = document.getElementById('newPwd').value;
        const confirmPwd = document.getElementById('confirmPwd').value;
        const errorMsg = document.getElementById('errorMsg');

        // 清空之前的错误提示
        errorMsg.style.display = 'none';
        errorMsg.innerText = '';

        // 1. 手机号格式校验（前端基础校验）
        const phoneReg = /^1[3-9]\d{9}$/;
        if (!phoneReg.test(phone)) {
            e.preventDefault();
            errorMsg.style.display = 'block';
            errorMsg.innerText = '请输入正确的11位手机号格式';
            return;
        }

        // 2. 密码校验（如果填写了新密码，必须满足条件）
        if (newPwd) {
            // 原密码不能为空
            if (!oldPwd) {
                e.preventDefault();
                errorMsg.style.display = 'block';
                errorMsg.innerText = '修改密码必须填写原密码';
                return;
            }
            // 新密码长度≥6位
            if (newPwd.length < 6) {
                e.preventDefault();
                errorMsg.style.display = 'block';
                errorMsg.innerText = '新密码长度不能少于6位';
                return;
            }
            // 两次密码一致
            if (newPwd !== confirmPwd) {
                e.preventDefault();
                errorMsg.style.display = 'block';
                errorMsg.innerText = '两次输入的新密码不一致';
                return;
            }
        }
    });

    // 修复：自动跳转逻辑（核心优化）
    window.onload = function() {
        // 方式1：直接读取服务端渲染的successMsg内容，更可靠
        const successMsgText = '${successMsg}'.trim();
        const successMsgElement = document.getElementById('successMsg');

        // 如果有成功提示内容，显示并触发跳转
        if (successMsgText !== '') {
            successMsgElement.style.display = 'block'; // 确保提示显示
            // 2秒后跳转到用户首页
            setTimeout(function() {
                window.location.href = '${pageContext.request.contextPath}/user/index';
            }, 2000);
        }
    };
</script>
</body>
</html>