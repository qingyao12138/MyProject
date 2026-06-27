<!DOCTYPE html>
<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>AI 智能客服</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/css/common.css">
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
            padding-top: 0 !important;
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

        .chat-container {
            max-width: 800px;
            margin: 0 auto 20px auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            overflow: hidden;
            position: relative;
            z-index: 1;
        }

        .chat-header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 18px 30px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            position: relative;
        }

        .header-left {
            display: flex;
            align-items: center;
            gap: 15px;
        }

        .back-btn {
            background: rgba(255, 255, 255, 0.2);
            border: none;
            color: white;
            width: 36px;
            height: 36px;
            border-radius: 50%;
            cursor: pointer;
            display: flex;
            align-items: center;
            justify-content: center;
            transition: all 0.2s;
            font-size: 16px;
        }

        .back-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            transform: translateX(-3px);
        }

        .header-center {
            flex: 1;
            text-align: center;
        }

        .chat-header h1 {
            margin: 0;
            font-size: 18px;
            font-weight: 600;
        }

        .chat-badge {
            display: inline-block;
            padding: 3px 10px;
            background: rgba(255,255,255,0.2);
            border-radius: 16px;
            font-size: 11px;
            margin-top: 6px;
        }

        .header-right {
            width: 36px;
        }

        .chat-messages {
            height: 400px;
            overflow-y: auto;
            padding: 24px;
            background: rgba(255, 255, 255, 0.6);
        }

        .message {
            margin-bottom: 16px;
            display: flex;
            align-items: flex-start;
        }

        /* 🔧 核心修正：用户消息布局，头像在气泡最右侧 */
        .message.user {
            justify-content: flex-end;
        }

        .message.ai {
            justify-content: flex-start;
        }

        .message-content {
            max-width: 70%;
            padding: 12px 18px;
            border-radius: 16px;
            line-height: 1.6;
            font-size: 14px;
        }

        .message.user .message-content {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border-bottom-right-radius: 6px;
            /* 🔧 修正：用户气泡在左，头像在右，给气泡加右边距 */
            margin-right: 8px;
        }

        .message.ai .message-content {
            background: rgba(255, 255, 255, 0.95);
            color: #1d1d1f;
            border-bottom-left-radius: 6px;
            box-shadow: 0 2px 8px rgba(0,0,0,0.08);
            border: 1px solid rgba(233, 233, 239, 0.6);
            /* 🔧 修正：AI气泡在右，头像在左，给气泡加左边距 */
            margin-left: 8px;
        }

        .avatar {
            width: 40px;
            height: 40px;
            border-radius: 50%;
            display: flex;
            align-items: center;
            justify-content: center;
            font-size: 20px;
            flex-shrink: 0;
        }

        .avatar.ai {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
        }

        .avatar.user {
            background: rgba(59, 130, 246, 0.15);
            color: #3b82f6;
        }

        .chat-input-area {
            padding: 20px;
            background: rgba(255, 255, 255, 0.9);
            border-top: 1px solid rgba(240, 240, 242, 0.8);
            display: flex;
            gap: 12px;
        }

        .chat-input-area input {
            flex: 1;
            padding: 12px 20px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 25px;
            font-size: 14px;
            outline: none;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.95);
        }

        .chat-input-area input:focus {
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .send-btn {
            padding: 12px 30px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 25px;
            cursor: pointer;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .send-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .quick-questions {
            padding: 16px 20px;
            background: rgba(245, 245, 247, 0.5);
            border-top: 1px solid rgba(240, 240, 242, 0.8);
        }

        .quick-questions strong {
            font-size: 13px;
            color: #6c6c70;
            display: block;
            margin-bottom: 10px;
        }

        .quick-question-tag {
            display: inline-block;
            padding: 6px 14px;
            background: rgba(255, 255, 255, 0.9);
            border: 1px solid rgba(59, 130, 246, 0.3);
            color: #3b82f6;
            border-radius: 20px;
            margin: 4px;
            cursor: pointer;
            font-size: 13px;
            transition: all 0.2s;
        }

        .quick-question-tag:hover {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border-color: #3b82f6;
            transform: translateY(-1px);
            box-shadow: 0 4px 8px rgba(59, 130, 246, 0.2);
        }

        .typing-indicator {
            display: inline-block;
            padding: 10px 15px;
            background: rgba(255, 255, 255, 0.95);
            border-radius: 16px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .typing-indicator span {
            display: inline-block;
            width: 8px;
            height: 8px;
            background: #3b82f6;
            border-radius: 50%;
            margin: 0 3px;
            animation: bounce 1.4s infinite;
        }

        .typing-indicator span:nth-child(2) { animation-delay: 0.2s; }
        .typing-indicator span:nth-child(3) { animation-delay: 0.4s; }

        @keyframes bounce {
            0%, 100% { transform: translateY(0); }
            50% { transform: translateY(-10px); }
        }

        /* 滚动条美化 */
        .chat-messages::-webkit-scrollbar {
            width: 6px;
        }

        .chat-messages::-webkit-scrollbar-track {
            background: rgba(0, 0, 0, 0.02);
        }

        .chat-messages::-webkit-scrollbar-thumb {
            background: rgba(59, 130, 246, 0.3);
            border-radius: 3px;
        }

        .chat-messages::-webkit-scrollbar-thumb:hover {
            background: rgba(59, 130, 246, 0.5);
        }
    </style>
</head>
<body>
<%-- <%@ include file="/WEB-INF/views/common/header.jsp" %> --%>

<div class="chat-container">
    <div class="chat-header">
        <div class="header-left">
            <button class="back-btn" onclick="window.history.back()"><i class="fas fa-arrow-left"></i></button>
        </div>
        <div class="header-center">
            <h1><i class="fas fa-robot"></i> AI 智能客服</h1>
            <div class="chat-badge">Powered by 阿里通义千问</div>
        </div>
        <div class="header-right"></div>
    </div>

    <div class="chat-messages" id="chatMessages">
        <div class="message ai">
            <div class="avatar ai"><i class="fas fa-robot"></i></div>
            <div class="message-content">
                您好！我是无人机配送系统的 AI 智能客服助手。<br>
                我可以帮您：<br>
                ✅ 查询运单状态<br>
                ✅ 处理售后问题<br>
                ✅ 解答配送疑问<br>
                ✅ 提供专业建议<br><br>
                请问有什么可以帮您？
            </div>
        </div>
    </div>

    <div class="quick-questions">
        <strong>常见问题：</strong>
        <span class="quick-question-tag" onclick="sendQuickQuestion('如何查询我的运单状态？')">如何查询运单状态？</span>
        <span class="quick-question-tag" onclick="sendQuickQuestion('运单延迟了怎么办？')">运单延迟怎么办？</span>
        <span class="quick-question-tag" onclick="sendQuickQuestion('如何取消运单？')">如何取消运单？</span>
        <span class="quick-question-tag" onclick="sendQuickQuestion('无人机配送安全吗？')">配送安全吗？</span>
        <span class="quick-question-tag" onclick="sendQuickQuestion('收费标准是什么？')">收费标准？</span>
    </div>

    <div class="chat-input-area">
        <input type="text" id="questionInput" placeholder="请输入您的问题..." onkeypress="if(event.keyCode===13) sendMessage()">
        <button class="send-btn" onclick="sendMessage()"><i class="fas fa-paper-plane"></i> 发送</button>
    </div>
</div>

<script>
    let currentWaybillId = null;
    let userWaybills = [];

    window.onload = function() {
        loadUserWaybills();
    };

    async function loadUserWaybills() {
        try {
            const response = await fetch('${pageContext.request.contextPath}/user/myWaybills?ajax=true');
            if (response.ok) {
                console.log('运单列表加载成功');
            }
        } catch (error) {
            console.error('加载运单列表失败:', error);
        }
    }

    function appendMessage(role, content) {
        const messagesDiv = document.getElementById('chatMessages');
        const avatarEmoji = role === 'ai' ? '🤖' : '👤';
        // 🔧 修正：用户消息的HTML结构，气泡在前，头像在后
        const messageHtml = role === 'user'
            ? '<div class="message ' + role + '">' +
            '<div class="message-content">' + content + '</div>' +
            '<div class="avatar ' + role + '">' + avatarEmoji + '</div>' +
            '</div>'
            : '<div class="message ' + role + '">' +
            '<div class="avatar ' + role + '">' + avatarEmoji + '</div>' +
            '<div class="message-content">' + content + '</div>' +
            '</div>';
        messagesDiv.insertAdjacentHTML('beforeend', messageHtml);
        messagesDiv.scrollTop = messagesDiv.scrollHeight;
    }

    function showTypingIndicator() {
        const messagesDiv = document.getElementById('chatMessages');
        const typingHtml =
            '<div class="message ai" id="typingIndicator">' +
            '<div class="avatar ai">🤖</div>' +
            '<div class="message-content">' +
            '<div class="typing-indicator"><span></span><span></span><span></span></div>' +
            '</div>' +
            '</div>';
        messagesDiv.insertAdjacentHTML('beforeend', typingHtml);
        messagesDiv.scrollTop = messagesDiv.scrollHeight;
    }

    function removeTypingIndicator() {
        const typingIndicator = document.getElementById('typingIndicator');
        if (typingIndicator) {
            typingIndicator.remove();
        }
    }

    async function sendMessage() {
        const input = document.getElementById('questionInput');
        const question = input.value.trim();

        if (!question) return;

        appendMessage('user', question);
        input.value = '';

        showTypingIndicator();

        try {
            const formData = new FormData();
            formData.append('question', question);

            const waybillCodeMatch = question.match(/[A-Z0-9]{10,}/i);
            if (waybillCodeMatch) {
                const waybillId = await getWaybillIdByCode(waybillCodeMatch[0]);
                if (waybillId) {
                    formData.append('waybillId', waybillId);
                    console.log('自动识别运单 ID:', waybillId);
                }
            } else if (currentWaybillId) {
                formData.append('waybillId', currentWaybillId);
            }

            const url = '${pageContext.request.contextPath}' + '/ai/chat';
            console.log('请求 URL:', url);
            console.log('请求数据:', question);

            const response = await fetch(url, {
                method: 'POST',
                body: formData
            });

            console.log('响应状态:', response.status);

            if (!response.ok) {
                throw new Error('HTTP error! status: ' + response.status);
            }

            const result = await response.json();
            console.log('响应结果:', result);
            console.log('回复内容:', result.answer);

            removeTypingIndicator();

            if (result.success) {
                console.log('准备显示 AI 回复:', result.answer);
                appendMessage('ai', result.answer);
                console.log('AI 回复已显示');
            } else {
                console.log('AI 回复失败:', result.message);
                appendMessage('ai', '❌ ' + (result.message || '回复失败'));
            }
        } catch (error) {
            console.error('发送消息失败:', error);
            removeTypingIndicator();
            appendMessage('ai', '❌ 发送失败：' + error.message);
        }
    }

    async function getWaybillIdByCode(waybillCode) {
        try {
            const response = await fetch('${pageContext.request.contextPath}/ai/waybill/search?code=' + encodeURIComponent(waybillCode));
            const result = await response.json();
            if (result.success && result.data) {
                return result.data.id;
            }
        } catch (error) {
            console.error('查询运单失败:', error);
        }
        return null;
    }

    function sendQuickQuestion(question) {
        document.getElementById('questionInput').value = question;
        sendMessage();
    }
</script>

</body>
</html>