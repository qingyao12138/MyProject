<!-- WEB-INF/views/login.jsp -->
<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>登录 - 无人机货物运送系统</title>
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
            display: flex;
            justify-content: center;
            align-items: center;
            padding: 20px;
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

        .login-container {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            padding: 48px 56px;
            border-radius: 24px;
            box-shadow: 0 8px 32px rgba(0, 0, 0, 0.06);
            border: 1px solid rgba(233, 233, 239, 0.6);
            width: 100%;
            max-width: 460px;
            animation: fadeInUp 0.5s ease;
            position: relative;
            z-index: 1;
        }

        @keyframes fadeInUp {
            from {
                opacity: 0;
                transform: translateY(20px);
            }
            to {
                opacity: 1;
                transform: translateY(0);
            }
        }

        .login-header {
            text-align: center;
            margin-bottom: 36px;
        }

        .login-icon {
            width: 72px;
            height: 72px;
            margin: 0 auto 20px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            border-radius: 20px;
            display: flex;
            align-items: center;
            justify-content: center;
            color: white;
            font-size: 36px;
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }

        h2 {
            color: #1d1d1f;
            font-size: 24px;
            font-weight: 600;
            margin-bottom: 8px;
        }

        .subtitle {
            color: #86868b;
            font-size: 14px;
        }

        .form-group {
            margin-bottom: 24px;
        }

        label {
            display: block;
            color: #6c6c70;
            margin-bottom: 8px;
            font-size: 14px;
            font-weight: 500;
        }

        .input-wrapper {
            position: relative;
        }

        .input-icon {
            position: absolute;
            left: 14px;
            top: 50%;
            transform: translateY(-50%);
            color: #a1a1a6;
            font-size: 16px;
            pointer-events: none;
        }

        input[type="text"],
        input[type="password"] {
            width: 100%;
            padding: 12px 16px 12px 44px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            transition: all 0.2s ease;
            background: rgba(255, 255, 255, 0.9);
        }

        input[type="text"]:focus,
        input[type="password"]:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .role-selector {
            background: rgba(245, 245, 247, 0.9);
            padding: 16px;
            border-radius: 16px;
            margin: 24px 0;
            display: flex;
            justify-content: center;
            gap: 32px;
            border: 1px solid rgba(240, 240, 242, 0.8);
        }

        .role-option {
            display: flex;
            align-items: center;
            cursor: pointer;
        }

        .role-option input[type="radio"] {
            margin-right: 8px;
            cursor: pointer;
            accent-color: #3b82f6;
            width: 16px;
            height: 16px;
        }

        .role-option span {
            color: #1d1d1f;
            font-size: 14px;
        }

        .btn-submit {
            width: 100%;
            padding: 14px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 600;
            cursor: pointer;
            transition: all 0.2s ease;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .btn-submit:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .btn-submit:active {
            transform: translateY(0);
        }

        .error-message {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            padding: 12px 16px;
            border-radius: 16px;
            margin-top: 16px;
            text-align: center;
            font-size: 14px;
            border: 1px solid rgba(233, 30, 99, 0.2);
        }

        .register-section {
            text-align: center;
            margin-top: 24px;
            padding-top: 24px;
            border-top: 1px solid rgba(240, 240, 242, 0.8);
        }

        .register-link {
            color: #3b82f6;
            text-decoration: none;
            font-size: 14px;
            transition: all 0.2s ease;
        }

        .register-link:hover {
            color: #2563eb;
            text-decoration: underline;
        }

        .forgot-password-link {
            display: block;
            text-align: center;
            margin-top: 12px;
        }

        .forgot-password-link a {
            color: #86868b;
            text-decoration: none;
            font-size: 13px;
            transition: all 0.2s ease;
        }

        .forgot-password-link a:hover {
            color: #3b82f6;
            text-decoration: underline;
        }

        .hidden {
            display: none;
        }
    </style>

    <script type="text/javascript">
        function toggleRegisterLink() {
            var roleRadios = document.getElementsByName('role');
            var registerLink = document.getElementById('registerLink');

            for (var i = 0; i < roleRadios.length; i++) {
                if (roleRadios[i].checked && roleRadios[i].value === 'admin') {
                    registerLink.classList.add('hidden');
                    break;
                } else {
                    registerLink.classList.remove('hidden');
                }
            }
        }

        window.onload = function() {
            toggleRegisterLink();

            var roleRadios = document.getElementsByName('role');
            for (var i = 0; i < roleRadios.length; i++) {
                roleRadios[i].addEventListener('change', toggleRegisterLink);
            }
        };
    </script>
</head>
<body>
<div class="login-container">
    <div class="login-header">
        <div class="login-icon"><i class="fas fa-drone"></i></div>
        <h2>无人机货物运送系统</h2>
        <p class="subtitle">安全 · 高效 · 智能配送</p>
    </div>
    
    <form action="${pageContext.request.contextPath}/login" method="post">
        <div class="form-group">
            <label for="username">账号</label>
            <div class="input-wrapper">
                <i class="input-icon">👤</i>
                <input type="text" id="username" name="username" placeholder="请输入账号" required>
            </div>
        </div>

        <div class="form-group">
            <label for="password">密码</label>
            <div class="input-wrapper">
                <i class="input-icon">🔒</i>
                <input type="password" id="password" name="password" placeholder="请输入密码" required>
            </div>
        </div>

        <div class="role-selector">
            <label class="role-option">
                <input type="radio" name="role" value="user" checked>
                <span><i class="fas fa-user"></i> 普通用户</span>
            </label>
            <label class="role-option">
                <input type="radio" name="role" value="admin">
                <span><i class="fas fa-shield-alt"></i> 管理员</span>
            </label>
        </div>

        <button type="submit" class="btn-submit">登录</button>
    </form>

    <!-- 错误提示 -->
    <c:if test="${not empty msg}">
        <div class="error-message">${msg}</div>
    </c:if>
    <!-- 注册链接 -->
    <div class="register-section">
        <a href="${pageContext.request.contextPath}/toRegister" class="register-link" id="registerLink">
            还没有账号？立即注册
        </a >
        <div class="forgot-password-link">
            <a href="${pageContext.request.contextPath}/toForgotPassword">忘记密码？</a>
        </div>
    </div>
</div>
</body>
</html>