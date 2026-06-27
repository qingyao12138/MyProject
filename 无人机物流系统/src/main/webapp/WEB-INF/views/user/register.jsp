<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<html>
<head>
    <title>用户注册</title>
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
            align-items: center;
            justify-content: center;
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

        /* 注册卡片 */
        .register-container {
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
            margin-bottom: 32px;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
        }

        .title i {
            color: #3b82f6;
            font-size: 32px;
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
        .register-btn {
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
        }

        .register-btn:hover {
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

        .login-link {
            text-align: center;
            margin-top: 20px;
            font-size: 14px;
            padding-top: 15px;
            border-top: 1px solid rgba(240, 240, 242, 0.8);
        }

        .login-link a {
            color: #3b82f6;
            text-decoration: none;
            font-weight: 500;
            transition: all 0.2s;
        }

        .login-link a:hover {
            color: #2563eb;
            text-decoration: underline;
        }

        .username-tip {
            font-size: 12px;
            color: #e91e63;
            margin-top: 4px;
            display: none;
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
    </style>
    <!-- 前端校验 + 注册成功自动提示+跳转 + 用户名重复校验 -->
    <script>
        // 全局变量：标记用户名是否重复
        let isUsernameUnique = true;
        let countdown = 0;
        let countdownTimer = null;

        // 页面加载完成后绑定用户名输入事件
        window.onload = function() {
            // 1. 注册成功提示逻辑（核心修改：无弹窗，仅页面提示 + 自动跳转）
            const successMsg = "<%= request.getAttribute("successMsg") != null ? request.getAttribute("successMsg") : "" %>";
            if (successMsg.includes("注册成功")) {
                // 第一步：在页面显示成功提示（已通过 JSP 渲染）
                // 第二步：2 秒后自动跳转到登录页（无需用户操作）
                setTimeout(function() {
                    window.location.href = "${pageContext.request.contextPath}/login";
                }, 2000); // 2000ms=2 秒，可根据需求调整
            }

            // 2. 新增：用户名输入框失去焦点时校验是否重复
            const usernameInput = document.getElementById("username");
            const usernameTip = document.createElement("div");
            usernameTip.className = "username-tip";
            usernameTip.id = "usernameTip";
            usernameInput.parentNode.appendChild(usernameTip);

            // 失去焦点触发校验
            usernameInput.addEventListener("blur", function() {
                checkUsernameUnique();
            });
            // 输入时隐藏提示（提升体验）
            usernameInput.addEventListener("input", function() {
                document.getElementById("usernameTip").style.display = "none";
                isUsernameUnique = true;
            });

            // 初始化倒计时按钮状态
            updateSendCodeButton();
        }

        // 发送验证码
        function sendVerificationCode() {
            if (countdown > 0) {
                return;
            }

            const email = document.getElementById("email").value.trim();
            
            // 验证邮箱格式
            const emailReg = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$/;
            if (!emailReg.test(email)) {
                alert("请输入正确的邮箱地址！");
                return;
            }

            const sendBtn = document.getElementById("sendCodeBtn");
            sendBtn.disabled = true;
            sendBtn.textContent = "发送中...";

            // 发送 AJAX 请求
            const xhr = new XMLHttpRequest();
            xhr.open("POST", "${pageContext.request.contextPath}/user/sendVerificationCode", true);
            xhr.setRequestHeader("Content-Type", "application/x-www-form-urlencoded");
            xhr.onreadystatechange = function() {
                if (xhr.readyState === 4 && xhr.status === 200) {
                    const result = JSON.parse(xhr.responseText);
                    if (result.success) {
                        alert(result.message);
                        // 开始倒计时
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

        // 开始倒计时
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

        // 更新发送按钮状态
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

        // 新增：校验用户名是否重复（前端异步请求后端接口）
        function checkUsernameUnique() {
            const username = document.getElementById("username").value.trim();
            const usernameTip = document.getElementById("usernameTip");

            // 先校验用户名是否为空/含汉字（基础校验）
            const chineseReg = /[\u4e00-\u9fa5]/;
            if (username === "") {
                usernameTip.textContent = "用户名不能为空！";
                usernameTip.style.display = "block";
                isUsernameUnique = false;
                return;
            }
            if (chineseReg.test(username)) {
                usernameTip.textContent = "用户名不能包含汉字！";
                usernameTip.style.display = "block";
                isUsernameUnique = false;
                return;
            }

            // 异步请求后端校验用户名是否重复
            const xhr = new XMLHttpRequest();
            xhr.open("GET", "${pageContext.request.contextPath}/user/checkUsername?username=" + encodeURIComponent(username), true);
            xhr.onreadystatechange = function() {
                if (xhr.readyState === 4 && xhr.status === 200) {
                    const result = JSON.parse(xhr.responseText);
                    if (result.exists) {
                        usernameTip.textContent = "该用户名已被注册，请更换！";
                        usernameTip.style.display = "block";
                        isUsernameUnique = false;
                    } else {
                        isUsernameUnique = true;
                    }
                }
            };
            xhr.send();
        }

        // 原有表单提交校验（新增用户名重复校验）
        function checkForm() {
            const username = document.getElementById("username").value.trim();
            const password = document.getElementById("password").value.trim();
            const phone = document.getElementById("phone").value.trim();
            const email = document.getElementById("email").value.trim();
            const verificationCode = document.getElementById("verificationCode").value.trim();

            // 1. 校验用户名不能包含汉字（保留不变）
            const chineseReg = /[\u4e00-\u9fa5]/;
            if (chineseReg.test(username)) {
                alert("用户名不能包含汉字，请重新输入！");
                return false;
            }

            // 2. 新增：校验用户名是否重复
            if (!isUsernameUnique) {
                alert("用户名已被注册，请更换！");
                return false;
            }

            // 3. 校验密码长度≥6位（保留不变）
            if (password.length < 6) {
                alert("密码长度不能少于6位，请重新输入！");
                return false;
            }

            // 4. 校验手机号格式（保留不变）
            const phoneReg = /^1[3-9]\d{9}$/;
            if (!phoneReg.test(phone)) {
                alert("请输入正确的11位手机号！");
                return false;
            }

            // 5. 校验邮箱格式
            const emailReg = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$/;
            if (!emailReg.test(email)) {
                alert("请输入正确的邮箱地址！");
                return false;
            }

            // 6. 校验验证码
            if (!verificationCode || verificationCode.length !== 6) {
                alert("请输入6位验证码！");
                return false;
            }

            return true;
        }
    </script>
</head>
<body>
<div class="register-container">
    <div class="title">
        <i class="fas fa-user-plus"></i> 用户注册
    </div>
    <%-- 注册失败提示（保留不变）--%>
    <% if (request.getAttribute("msg") != null) { %>
    <div class="msg"><%= request.getAttribute("msg") %></div>
    <% } %>
    <%-- 注册成功提示（仅页面显示，2秒后自动跳转）--%>
    <% if (request.getAttribute("successMsg") != null) { %>
    <div class="success-msg"><%= request.getAttribute("successMsg") %></div>
    <% } %>
    <!-- 绑定前端校验事件（保留不变） -->
    <form action="${pageContext.request.contextPath}/user/register" method="post" onsubmit="return checkForm()">
        <div class="form-item">
            <label for="username">用户名</label>
            <input type="text" id="username" name="username" required placeholder="请输入用户名（不可含汉字）">
        </div>
        <div class="form-item">
            <label for="password">密码</label>
            <input type="password" id="password" name="password" required placeholder="请输入密码（不少于6位）">
        </div>
        <!-- 手机号改为必填（保留不变） -->
        <div class="form-item">
            <label for="phone">手机号</label>
            <input type="text" id="phone" name="phone" required placeholder="请输入11位手机号">
        </div>
        <!-- 新增：邮箱输入框 -->
        <div class="form-item">
            <label for="email">邮箱</label>
            <div class="code-item">
                <input type="email" id="email" name="email" required placeholder="请输入邮箱地址">
                <button type="button" id="sendCodeBtn" class="send-code-btn" onclick="sendVerificationCode()">获取验证码</button>
            </div>
        </div>
        <!-- 新增：验证码输入框 -->
        <div class="form-item">
            <label for="verificationCode">验证码</label>
            <input type="text" id="verificationCode" name="verificationCode" required placeholder="请输入6位验证码" maxlength="6">
        </div>
        <div class="form-item">
            <label for="address">地址（选填）</label>
            <input type="text" id="address" name="address" placeholder="请输入地址（选填）">
        </div>
        <button type="submit" class="register-btn">注册</button>
    </form>
    <div class="login-link">
        已有账号？<a href="${pageContext.request.contextPath}/login">立即登录</a>
    </div>
</div>
</body>
</html>