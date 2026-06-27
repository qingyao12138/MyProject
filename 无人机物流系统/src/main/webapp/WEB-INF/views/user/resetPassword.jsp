<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<html>
<head>
    <title>重置密码 - 无人机货物运送系统</title>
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
            align-items: center;
            justify-content: center;
            padding: 20px;
        }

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

        .container {
            width: 100%;
            max-width: 460px;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            padding: 48px 40px;
            border-radius: 24px;
            box-shadow: 0 8px 32px rgba(0, 0, 0, 0.06);
            border: 1px solid rgba(233, 233, 239, 0.6);
            position: relative;
            z-index: 1;
        }

        .title {
            text-align: center;
            font-size: 28px;
            font-weight: 600;
            color: #1d1d1f;
            margin-bottom: 12px;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
        }

        .title i {
            color: #3b82f6;
            font-size: 32px;
        }

        .subtitle {
            text-align: center;
            color: #86868b;
            font-size: 14px;
            margin-bottom: 32px;
        }

        .form-item {
            margin-bottom: 20px;
        }

        .form-item label {
            display: block;
            margin-bottom: 8px;
            color: #6c6c70;
            font-size: 14px;
            font-weight: 500;
        }

        .form-item input {
            width: 100%;
            padding: 14px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 15px;
            background: rgba(255, 255, 255, 0.9);
            transition: all 0.2s;
        }

        .form-item input:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .submit-btn {
            width: 100%;
            padding: 14px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 600;
            cursor: pointer;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
            margin-top: 8px;
        }

        .submit-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .msg {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            padding: 12px 16px;
            border-radius: 16px;
            text-align: center;
            margin-bottom: 15px;
            font-size: 14px;
            border: 1px solid rgba(233, 30, 99, 0.2);
        }

        .success-msg {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            padding: 12px 16px;
            border-radius: 16px;
            text-align: center;
            margin-bottom: 15px;
            font-size: 14px;
            border: 1px solid rgba(76, 175, 80, 0.2);
        }

        .back-link {
            text-align: center;
            margin-top: 20px;
            font-size: 14px;
        }

        .back-link a {
            color: #3b82f6;
            text-decoration: none;
            font-weight: 500;
        }

        .back-link a:hover {
            text-decoration: underline;
        }

        .password-tip {
            font-size: 12px;
            color: #86868b;
            margin-top: 4px;
        }
    </style>
    <script>
        function checkForm() {
            const newPwd = document.getElementById("newPwd").value.trim();
            const confirmPwd = document.getElementById("confirmPwd").value.trim();

            if (newPwd.length < 6) {
                alert("新密码长度不能少于6位！");
                return false;
            }

            if (newPwd !== confirmPwd) {
                alert("两次输入的密码不一致！");
                return false;
            }

            return true;
        }

        // 重置成功后自动跳转
        window.onload = function() {
            const successMsg = "<%= request.getAttribute("successMsg") != null ? request.getAttribute("successMsg") : "" %>";
            if (successMsg.includes("密码重置成功")) {
                setTimeout(function() {
                    window.location.href = "${pageContext.request.contextPath}/login";
                }, 2000);
            }
        };
    </script>
</head>
<body>
<div class="container">
    <div class="title">
        <i class="fas fa-lock"></i> 重置密码
    </div>
    <p class="subtitle">请输入新密码</p>
    
    <% if (request.getAttribute("msg") != null) { %>
    <div class="msg"><%= request.getAttribute("msg") %></div>
    <% } %>
    <% if (request.getAttribute("successMsg") != null) { %>
    <div class="success-msg"><%= request.getAttribute("successMsg") %></div>
    <% } %>
    
    <form action="${pageContext.request.contextPath}/user/resetPassword" method="post" onsubmit="return checkForm()">
        <input type="hidden" name="email" value="${email}">
        <div class="form-item">
            <label for="newPwd">新密码</label>
            <input type="password" id="newPwd" name="newPwd" required placeholder="请输入新密码（至少6位）">
            <div class="password-tip">密码长度不能少于6位</div>
        </div>
        <div class="form-item">
            <label for="confirmPwd">确认密码</label>
            <input type="password" id="confirmPwd" name="confirmPwd" required placeholder="请再次输入新密码">
        </div>
        <button type="submit" class="submit-btn">确认重置</button>
    </form>
    
    <div class="back-link">
        <a href="${pageContext.request.contextPath}/login">返回登录</a>
    </div>
</div>
</body>
</html>
