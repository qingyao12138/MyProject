<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<html>
<head>
    <title>忘记密码 - 无人机货物运送系统</title>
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

        .code-item {
            display: flex;
            gap: 10px;
        }

        .code-item input {
            flex: 1;
        }

        .send-code-btn {
            padding: 14px 20px;
            background: linear-gradient(135deg, #10b981 0%, #34d399 100%);
            color: white;
            border: none;
            border-radius: 12px;
            font-size: 14px;
            font-weight: 600;
            cursor: pointer;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(16, 185, 129, 0.2);
            white-space: nowrap;
        }

        .send-code-btn:hover:not(:disabled) {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(16, 185, 129, 0.3);
            background: linear-gradient(135deg, #059669 0%, #10b981 100%);
        }

        .send-code-btn:disabled {
            background: #d1d5db;
            cursor: not-allowed;
            box-shadow: none;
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
    </style>
    <script>
        let countdown = 0;
        let countdownTimer = null;

        window.onload = function() {
            updateSendCodeButton();
        }

        function sendVerificationCode() {
            if (countdown > 0) {
                return;
            }

            const email = document.getElementById("email").value.trim();
            
            const emailReg = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$/;
            if (!emailReg.test(email)) {
                alert("请输入正确的邮箱地址！");
                return;
            }

            const sendBtn = document.getElementById("sendCodeBtn");
            sendBtn.disabled = true;
            sendBtn.textContent = "发送中...";

            const xhr = new XMLHttpRequest();
            xhr.open("POST", "${pageContext.request.contextPath}/user/sendVerificationCode", true);
            xhr.setRequestHeader("Content-Type", "application/x-www-form-urlencoded");
            xhr.onreadystatechange = function() {
                if (xhr.readyState === 4 && xhr.status === 200) {
                    const result = JSON.parse(xhr.responseText);
                    if (result.success) {
                        alert(result.message);
                        startCountdown();
                    } else {
                        alert(result.message);
                        sendBtn.disabled = false;
                        sendBtn.textContent = "获取验证码";
                    }
                }
            };
            xhr.send("email=" + encodeURIComponent(email));
        }

        function startCountdown() {
            countdown = 60;
            updateSendCodeButton();
            
            countdownTimer = setInterval(function() {
                countdown--;
                updateSendCodeButton();
                
                if (countdown <= 0) {
                    clearInterval(countdownTimer);
                    const sendBtn = document.getElementById("sendCodeBtn");
                    sendBtn.disabled = false;
                    sendBtn.textContent = "获取验证码";
                }
            }, 1000);
        }

        function updateSendCodeButton() {
            const sendBtn = document.getElementById("sendCodeBtn");
            if (countdown > 0) {
                sendBtn.disabled = true;
                sendBtn.textContent = countdown + "s 后重新获取";
            } else {
                sendBtn.disabled = false;
                sendBtn.textContent = "获取验证码";
            }
        }

        function checkForm() {
            const email = document.getElementById("email").value.trim();
            const code = document.getElementById("code").value.trim();

            const emailReg = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$/;
            if (!emailReg.test(email)) {
                alert("请输入正确的邮箱地址！");
                return false;
            }

            if (!code || code.length !== 6) {
                alert("请输入6位验证码！");
                return false;
            }

            return true;
        }
    </script>
</head>
<body>
<div class="container">
    <div class="title">
        <i class="fas fa-key"></i> 忘记密码
    </div>
    <p class="subtitle">请输入注册时的邮箱，我们将发送验证码</p>
    
    <% if (request.getAttribute("msg") != null) { %>
    <div class="msg"><%= request.getAttribute("msg") %></div>
    <% } %>
    <% if (request.getAttribute("successMsg") != null) { %>
    <div class="success-msg"><%= request.getAttribute("successMsg") %></div>
    <% } %>
    
    <form action="${pageContext.request.contextPath}/user/verifyForgotPassword" method="post" onsubmit="return checkForm()">
        <div class="form-item">
            <label for="email">邮箱地址</label>
            <div class="code-item">
                <input type="email" id="email" name="email" required placeholder="请输入注册邮箱">
                <button type="button" id="sendCodeBtn" class="send-code-btn" onclick="sendVerificationCode()">获取验证码</button>
            </div>
        </div>
        <div class="form-item">
            <label for="code">验证码</label>
            <input type="text" id="code" name="code" required placeholder="请输入6位验证码" maxlength="6">
        </div>
        <button type="submit" class="submit-btn">验证并重置密码</button>
    </form>
    
    <div class="back-link">
        <a href="${pageContext.request.contextPath}/login">返回登录</a>
    </div>
</div>
</body>
</html>
