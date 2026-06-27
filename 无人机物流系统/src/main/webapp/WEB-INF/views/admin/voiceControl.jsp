<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>AI 语音控制无人机</title>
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

        .container {
            max-width: 1200px;
            margin: 32px auto;
            padding: 0 32px;
            position: relative;
            z-index: 1;
        }

        .page-title {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 24px 32px;
            margin-bottom: 28px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            display: flex;
            align-items: center;
            justify-content: space-between;
        }

        .page-title h1 {
            font-size: 24px;
            font-weight: 500;
            color: #1d1d1f;
            margin: 0;
            display: flex;
            align-items: center;
            gap: 12px;
        }

        .page-title h1 i {
            color: #3b82f6;
        }

        .ai-badge {
            display: inline-block;
            padding: 5px 12px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border-radius: 20px;
            font-size: 12px;
            font-weight: bold;
            margin-left: 10px;
        }

        .back-btn {
            padding: 8px 20px;
            background: rgba(59, 130, 246, 0.1);
            color: #3b82f6;
            border: 2px solid #3b82f6;
            border-radius: 30px;
            cursor: pointer;
            font-size: 14px;
            font-weight: bold;
            transition: all 0.3s;
            text-decoration: none;
            display: inline-block;
        }

        .back-btn:hover {
            background: rgba(59, 130, 246, 0.2);
            transform: translateY(-2px);
            box-shadow: 0 5px 15px rgba(59, 130, 246, 0.3);
        }

        .card {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 32px;
            margin-bottom: 24px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            transition: all 0.2s;
        }

        .card-title {
            font-size: 20px;
            font-weight: 600;
            color: #1d1d1f;
            margin-bottom: 20px;
            padding-bottom: 12px;
            border-bottom: 2px solid #3b82f6;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .drone-select-card {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
        }

        .drone-select-card label {
            font-size: 18px;
            font-weight: bold;
            display: flex;
            align-items: center;
            gap: 10px;
            margin-bottom: 15px;
        }

        .drone-select-card select {
            padding: 12px 20px;
            font-size: 16px;
            border: none;
            border-radius: 12px;
            min-width: 280px;
            outline: none;
            background: white;
            color: #1d1d1f;
        }

        #droneInfo {
            margin-top: 15px;
            font-size: 14px;
        }

        .voice-btn {
            padding: 18px 40px;
            font-size: 18px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 50px;
            cursor: pointer;
            transition: all 0.3s;
            margin: 10px 0 25px 0;
            font-weight: bold;
            display: inline-flex;
            align-items: center;
            gap: 10px;
        }

        .voice-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 8px 20px rgba(59, 130, 246, 0.3);
        }

        .voice-btn.recording {
            background: linear-gradient(135deg, #f093fb 0%, #f5576c 100%);
            animation: pulse 1s infinite;
        }

        @keyframes pulse {
            0%, 100% { transform: scale(1); }
            50% { transform: scale(1.05); }
        }

        .text-input-area {
            display: flex;
            gap: 12px;
            margin-bottom: 30px;
        }

        .text-input-area input {
            flex: 1;
            padding: 14px 18px;
            border: 2px solid #e5e7eb;
            border-radius: 12px;
            font-size: 16px;
            outline: none;
            transition: all 0.2s;
        }

        .text-input-area input:focus {
            border-color: #3b82f6;
        }

        .text-input-area button {
            padding: 14px 30px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 12px;
            cursor: pointer;
            font-size: 16px;
            font-weight: 500;
            transition: all 0.2s;
        }

        .text-input-area button:hover {
            transform: translateY(-2px);
        }

        .info-grid {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
            gap: 18px;
            margin: 25px 0;
        }

        .info-card {
            padding: 22px;
            background: #f9fafb;
            border-radius: 16px;
            border-left: 4px solid #3b82f6;
        }

        .info-card h4 {
            margin: 0 0 12px 0;
            color: #3b82f6;
            font-size: 15px;
            font-weight: 600;
            display: flex;
            align-items: center;
            gap: 6px;
        }

        .info-card .content {
            font-size: 16px;
            color: #1d1d1f;
            min-height: 24px;
            line-height: 1.5;
        }

        .feedback-box {
            margin-top: 25px;
            padding: 22px;
            border-radius: 16px;
            border-left: 5px solid #28a745;
            display: none;
        }

        .feedback-success {
            background: linear-gradient(135deg, #d1fae5 0%, #a7f3d0 100%);
        }

        .feedback-error {
            background: linear-gradient(135deg, #fee2e2 0%, #fecaca 100%);
            border-left-color: #dc2626;
        }

        .feedback-title {
            font-size: 16px;
            font-weight: bold;
            margin-bottom: 10px;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .feedback-content {
            font-size: 17px;
            line-height: 1.6;
        }

        .tips-box {
            background: linear-gradient(135deg, #fffbeb 0%, #fef3c7 100%);
            border-left: 5px solid #f59e0b;
            padding: 20px;
            border-radius: 16px;
            margin-top: 20px;
        }

        .tips-box h4 {
            margin: 0 0 12px 0;
            color: #92400e;
            font-weight: 600;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .tips-box ul {
            margin: 0;
            padding-left: 22px;
            color: #92400e;
        }

        .tips-box li {
            margin: 6px 0;
        }

        .operation-item {
            padding: 20px;
            border-left: 4px solid #f59e0b;
            background: #f9fafb;
            margin: 12px 0;
            border-radius: 12px;
            box-shadow: 0 2px 8px rgba(0,0,0,0.05);
        }

        .operation-item strong {
            color: #374151;
        }

        .status-badge {
            display: inline-block;
            padding: 4px 10px;
            border-radius: 6px;
            font-size: 12px;
            font-weight: bold;
            margin-left: 8px;
        }

        .status-0 { background: #f59e0b; color: #000; }
        .status-1 { background: #3b82f6; color: #fff; }
        .status-2 { background: #10b981; color: #fff; }
        .status-3 { background: #ef4444; color: #fff; }

        .disabled-overlay {
            opacity: 0.5;
            pointer-events: none;
        }

        img {
            max-width: 100%;
            border-radius: 8px;
        }
    </style>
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

<div class="container">
    <div class="page-title">
        <h1><i class="fas fa-microphone"></i> AI 语音控制无人机 <span class="ai-badge">AI 智能识别</span></h1>
    </div>

    <div class="card drone-select-card">
        <label><i class="fas fa-plane"></i> 选择无人机</label>
        <select id="droneSelect" onchange="onDroneChange()">
            <option value="">请选择要操作的无人机...</option>
        </select>
        <div id="droneInfo" style="margin-top: 15px; font-size: 14px; display: none;">
            <span id="droneStatusText"></span>
        </div>
    </div>

    <div id="voiceInputArea" class="card disabled-overlay">
        <div style="text-align: center;">
            <button id="voiceBtn" class="voice-btn" onclick="toggleRecording()">
                <i class="fas fa-microphone"></i> 按住说话
            </button>

            <div class="text-input-area">
                <input type="text" id="commandText" placeholder="请先选择无人机，然后输入文字指令..." disabled>
                <button onclick="sendTextCommand()" id="sendBtn" disabled>发送指令</button>
            </div>
        </div>

        <div class="info-grid">
            <div class="info-card">
                <h4><i class="fas fa-comment"></i> 识别内容</h4>
                <div id="recognizedContent" class="content">等待语音输入...</div>
            </div>

            <div class="info-card">
                <h4><i class="fas fa-check-circle"></i> 识别结果</h4>
                <div id="recognitionResult" class="content">等待识别...</div>
            </div>

            <div class="info-card">
                <h4><i class="fas fa-robot"></i> 无人机执行状态</h4>
                <div id="droneExecuteStatus" class="content">等待指令...</div>
            </div>

            <div class="info-card">
                <h4><i class="fas fa-lightbulb"></i> 系统支持指令</h4>
                <div class="content" style="font-size: 14px;">
                    起飞、降落、悬停、前进、后退、左转、右转、上升、下降、返航、拍照
                </div>
            </div>
        </div>

        <div id="feedbackBox" class="feedback-box">
            <div class="feedback-title">🤖 AI 回复</div>
            <div id="feedbackContent" class="feedback-content"></div>
        </div>

        <div class="tips-box">
            <h4><i class="fas fa-info-circle"></i> 使用提示</h4>
            <ul>
                <li>请先从上方下拉框选择要操作的无人机</li>
                <li>点击"按住说话"按钮，然后说出指令（如：起飞、降落、前进等）</li>
                <li>系统会自动识别语音并显示识别内容</li>
                <li>识别成功后，无人机将执行相应操作</li>
                <li>可以在下方查看无人机操作历史</li>
            </ul>
        </div>
    </div>

    <div class="card">
        <div class="card-title"><i class="fas fa-history"></i> 无人机操作历史</div>
        <div id="operationsList">
            <p style="text-align: center; color: #999;">请先选择无人机...</p>
        </div>
    </div>
</div>

<script>
    let isRecording = false;
    let mediaRecorder;
    let audioChunks = [];
    let speechRecognition = null;
    let selectedDroneId = null;
    let currentOperationId = null;

    function initSpeechRecognition() {
        if ('webkitSpeechRecognition' in window || 'SpeechRecognition' in window) {
            const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
            speechRecognition = new SpeechRecognition();
            speechRecognition.lang = 'zh-CN';
            speechRecognition.continuous = false;
            speechRecognition.interimResults = false;

            speechRecognition.onstart = () => {
                document.getElementById('recognizedContent').textContent = '正在录音，请说话...';
                document.getElementById('recognitionResult').textContent = '识别中...';
            };

            speechRecognition.onresult = (event) => {
                const transcript = event.results[0][0].transcript;
                console.log('识别结果:', transcript);

                document.getElementById('recognizedContent').textContent = transcript;
                document.getElementById('recognitionResult').textContent = '识别成功：' + transcript;

                sendTextCommandWithResult(transcript);
            };

            speechRecognition.onerror = (event) => {
                console.error('语音识别错误:', event.error);
                resetRecordingUI();
                document.getElementById('recognitionResult').textContent = '识别失败';

                if (event.error === 'no-speech') {
                    showAIFeedback('未检测到语音，请重新尝试', false);
                } else if (event.error === 'audio-capture') {
                    showAIFeedback('无法访问麦克风，请检查权限设置', false);
                } else {
                    showAIFeedback('语音识别失败：' + event.error, false);
                }
            };

            speechRecognition.onend = () => {
                console.log('语音识别结束');
                resetRecordingUI();
            };

            return true;
        } else {
            return false;
        }
    }

    function onDroneChange() {
        const select = document.getElementById('droneSelect');
        const droneInfo = document.getElementById('droneInfo');
        const droneStatusText = document.getElementById('droneStatusText');
        const voiceInputArea = document.getElementById('voiceInputArea');
        const commandInput = document.getElementById('commandText');
        const sendBtn = document.getElementById('sendBtn');

        if (select.value) {
            selectedDroneId = select.value;
            droneInfo.style.display = 'block';
            droneStatusText.textContent = '✅ 已选择：无人机-' + select.value + '，可以开始操作';
            voiceInputArea.classList.remove('disabled-overlay');
            commandInput.disabled = false;
            sendBtn.disabled = false;
            commandInput.placeholder = '例如：起飞、降落、前进...';

            loadDroneOperations();
        } else {
            selectedDroneId = null;
            droneInfo.style.display = 'none';
            voiceInputArea.classList.add('disabled-overlay');
            commandInput.disabled = true;
            sendBtn.disabled = true;
            commandInput.placeholder = '请先选择无人机，然后输入文字指令...';
            document.getElementById('operationsList').innerHTML = '<p style="text-align: center; color: #999;">请先选择无人机...</p>';
        }
    }

    async function toggleRecording() {
        if (!selectedDroneId) {
            showAIFeedback('请先选择无人机！', false);
            return;
        }

        if (!isRecording) {
            if (initSpeechRecognition()) {
                try {
                    speechRecognition.start();
                    isRecording = true;
                    updateRecordingUI(true);
                } catch (err) {
                    console.error('启动语音识别失败:', err);
                    showAIFeedback('启动语音识别失败：' + err.message, false);
                    resetRecordingUI();
                }
            } else {
                showAIFeedback('您的浏览器不支持语音识别，请使用 Chrome 或 Edge 浏览器', false);
            }
        } else {
            if (speechRecognition) {
                speechRecognition.stop();
            }
            resetRecordingUI();
        }
    }

    function updateRecordingUI(isRecording) {
        const voiceBtn = document.getElementById('voiceBtn');
        const commandInput = document.getElementById('commandText');

        if (isRecording) {
            voiceBtn.innerHTML = '<i class="fas fa-stop"></i> 停止录音';
            voiceBtn.classList.add('recording');
            commandInput.placeholder = '🎤 正在录音，请说话...';
        } else {
            voiceBtn.innerHTML = '<i class="fas fa-microphone"></i> 按住说话';
            voiceBtn.classList.remove('recording');
            commandInput.placeholder = '例如：起飞、降落、前进...';
        }
    }

    function resetRecordingUI() {
        isRecording = false;
        updateRecordingUI(false);
    }

    async function sendTextCommandWithResult(text) {
        const commandInput = document.getElementById('commandText');
        commandInput.value = '正在执行：' + text;
        document.getElementById('droneExecuteStatus').textContent = '指令接收中...';
        showAIFeedback('正在识别指令：" ' + text + ' "...', true);

        const formData = new FormData();
        formData.append('commandText', text);
        formData.append('droneId', selectedDroneId);

        try {
            const response = await fetch('${pageContext.request.contextPath}/ai/voice/text', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/x-www-form-urlencoded'
                },
                body: new URLSearchParams(formData)
            });

            const result = await response.json();

            if (result.success) {
                document.getElementById('recognitionResult').textContent = '✅ 识别成功：' + text;
                document.getElementById('droneExecuteStatus').textContent = '✅ ' + result.message;
                showAIFeedback(result.message, true);
                loadDroneOperations();
                commandInput.value = text;
            } else {
                document.getElementById('droneExecuteStatus').textContent = '❌ 执行失败';
                showAIFeedback(result.message, false);
                commandInput.value = text;
            }
        } catch (error) {
            document.getElementById('droneExecuteStatus').textContent = '❌ 发送失败';
            showAIFeedback('发送失败：' + error.message, false);
            commandInput.value = text;
        }
    }

    async function sendAudioCommand(audioBlob) {
        if (!selectedDroneId) {
            showAIFeedback('请先选择无人机！', false);
            return;
        }

        const formData = new FormData();
        formData.append('audio', audioBlob);
        formData.append('droneId', selectedDroneId);

        const baseUrl = '${pageContext.request.contextPath}';
        const url = baseUrl + '/ai/voice/command';

        console.log('=== 开始发送请求 ===');
        console.log('请求 URL:', url);
        console.log('音频文件大小:', audioBlob.size, 'bytes');

        const commandInput = document.getElementById('commandText');
        const originalPlaceholder = commandInput.placeholder;
        commandInput.placeholder = '🎤 正在识别语音...';
        commandInput.value = '正在识别...';
        document.getElementById('droneExecuteStatus').textContent = '正在识别语音...';
        showAIFeedback('正在识别语音...', true);

        try {
            const response = await fetch(url, {
                method: 'POST',
                body: formData
            });

            console.log('=== 收到响应 ===');
            console.log('响应状态:', response.status);

            const responseText = await response.text();
            console.log('原始响应内容:', responseText);

            const contentType = response.headers.get('content-type');
            if (!contentType || !contentType.includes('application/json')) {
                console.error('返回的不是 JSON，内容:', responseText.substring(0, 500));
                throw new Error('服务器返回了非 JSON 响应。状态码：' + response.status);
            }

            const result = JSON.parse(responseText);
            console.log('解析后的 JSON:', result);

            commandInput.placeholder = originalPlaceholder;

            if (result.success) {
                if (result.recognizedText) {
                    commandInput.value = result.recognizedText;
                    document.getElementById('recognizedContent').textContent = result.recognizedText;
                    document.getElementById('recognitionResult').textContent = '✅ 识别成功：' + result.recognizedText;
                }
                document.getElementById('droneExecuteStatus').textContent = '✅ ' + result.message;
                showAIFeedback(result.message, true);
                loadDroneOperations();
            } else {
                commandInput.value = '';
                document.getElementById('droneExecuteStatus').textContent = '❌ 执行失败';
                showAIFeedback(result.message || '操作失败', false);
            }
        } catch (error) {
            console.error('=== 请求失败 ===');
            console.error('错误详情:', error);
            commandInput.placeholder = originalPlaceholder;
            commandInput.value = '';
            document.getElementById('droneExecuteStatus').textContent = '❌ 发送失败';
            showAIFeedback('发送失败：' + error.message, false);
        }
    }

    function showAIFeedback(text, isSuccess) {
        const feedbackBox = document.getElementById('feedbackBox');
        const feedbackContent = document.getElementById('feedbackContent');

        feedbackContent.textContent = text;
        feedbackBox.style.display = 'block';

        if (isSuccess) {
            feedbackBox.className = 'feedback-box feedback-success';
        } else {
            feedbackBox.className = 'feedback-box feedback-error';
        }

        setTimeout(() => {
            feedbackBox.style.display = 'none';
        }, 15000);
    }

    async function loadDroneOperations() {
        if (!selectedDroneId) {
            document.getElementById('operationsList').innerHTML = '<p style="text-align: center; color: #999;">请先选择无人机...</p>';
            return;
        }

        try {
            const response = await fetch('${pageContext.request.contextPath}/ai/drone/operations?droneId=' + selectedDroneId);

            if (!response.ok) {
                console.error('加载操作历史失败，HTTP 状态码:', response.status);
                document.getElementById('operationsList').innerHTML = '<p style="text-align: center; color: #999;">加载失败（' + response.status + '），请刷新重试</p>';
                return;
            }

            const result = await response.json();
            console.log('=== 无人机操作历史响应数据 ===', result);

            if (result.success === true && result.data && result.data.length > 0) {
                const operationsHtml = result.data.map((op, index) => {
                    console.log('操作记录 ' + index + ':', op);

                    const operationName = op.operationName || '未知';
                    const voiceCommand = op.voiceCommand || '无';
                    const aiResponse = op.aiResponse || '无';
                    const operationResult = op.operationResult || '待执行';
                    const statusText = {
                        '0': '待执行',
                        '1': '执行中',
                        '2': '已完成',
                        '3': '执行失败'
                    }[op.operationStatus] || '未知';
                    const dateStr = op.createTime ? new Date(op.createTime).toLocaleString() : '未知时间';

                    let imageHtml = '';
                    if (op.imageUrl && op.imageUrl.trim() !== '') {
                        const stableImageUrl = op.imageUrl + '&_=' + new Date().getTime();
                        console.log('显示图片:', stableImageUrl);
                        imageHtml = '<div style="margin-top: 10px; padding: 10px; background: #f0f0f0; border-radius: 5px;"><img src="' + stableImageUrl + '" alt="AI 俯拍图" style="max-width: 100%; border-radius: 5px; border: 2px solid #3b82f6; cursor: pointer;" onclick="viewImage(this.src)"/><div style="text-align: center; margin-top: 5px; font-size: 12px; color: #666;">📷 AI 俯拍图（点击放大）</div></div>';
                    } else {
                        console.log('没有图片 URL');
                    }

                    return '<div class="operation-item">' +
                        '<div><strong>操作:</strong> ' + operationName + ' <span class="status-badge status-' + op.operationStatus + '">' + statusText + '</span></div>' +
                        '<div style="margin-top: 5px;"><strong>🎤 指令:</strong> ' + voiceCommand + '</div>' +
                        '<div style="margin-top: 5px;"><strong>🤖 AI 回复:</strong> ' + aiResponse + '</div>' +
                        '<div style="margin-top: 5px;"><strong>📝 结果:</strong> ' + operationResult + '</div>' +
                        '<div style="margin-top: 5px; font-size: 13px; color: #999;">⏰ ' + dateStr + '</div>' +
                        imageHtml +
                        '</div>';
                }).join('');

                document.getElementById('operationsList').innerHTML = operationsHtml;
            } else {
                document.getElementById('operationsList').innerHTML = '<p style="text-align: center; color: #999;">暂无操作记录</p>';
            }
        } catch (error) {
            console.error('加载操作历史失败详情:', error);
            document.getElementById('operationsList').innerHTML = '<p style="text-align: center; color: #999;">加载失败，请检查网络</p>';
        }
    }

    function generateAerialPhoto(operationName, operationResult) {
        const width = 600;
        const height = 400;
        const randomSeed = Math.floor(Math.random() * 10000);
        return 'https://picsum.photos/' + width + '/' + height + '?random=' + randomSeed;
    }

    function viewImage(src) {
        const modal = document.createElement('div');
        modal.style.cssText = 'position: fixed; top: 0; left: 0; width: 100%; height: 100%; background: rgba(0,0,0,0.8); z-index: 9999; display: flex; justify-content: center; align-items: center; cursor: pointer;';
        modal.innerHTML = '<img src="' + src + '" style="max-width: 90%; max-height: 90%; border-radius: 10px;"/>';
        modal.onclick = function() {
            document.body.removeChild(modal);
        };
        document.body.appendChild(modal);
    }

    window.onload = () => {
        if (!initSpeechRecognition()) {
            console.log('浏览器不支持语音识别，使用备用方案');
        }
        loadDroneList();
    };

    async function loadDroneList() {
        try {
            const response = await fetch('${pageContext.request.contextPath}/ai/drones');

            if (!response.ok) {
                throw new Error('HTTP status ' + response.status);
            }

            const result = await response.json();
            const select = document.getElementById('droneSelect');

            if (result.success && result.data && result.data.length > 0) {
                select.innerHTML = '<option value="">请选择要操作的无人机...</option>';

                result.data.forEach(drone => {
                    const droneId = drone.id || 0;
                    const droneCode = drone.droneCode || ('无人机-' + drone.id);
                    const status = drone.status || 0;
                    const power = drone.remainingPower || 0;

                    const statusText = {
                        '0': '空闲',
                        '1': '忙碌',
                        '2': '故障',
                        '3': '维护'
                    }[status] || '未知';

                    if (status === 1) {
                        const option = document.createElement('option');
                        option.value = droneId;
                        option.textContent = droneCode + '（' + statusText + '）- 电量：' + power + '%';
                        option.dataset.status = status;
                        option.dataset.name = droneCode;

                        select.appendChild(option);
                    }
                });

                const busyCount = result.data.filter(d => d.status === 1).length;
                if (busyCount === 0) {
                    select.innerHTML = '<option value="">暂无忙碌的无人机</option>';
                }
                console.log('无人机列表加载成功，忙碌的共' + busyCount + '架');
            } else {
                console.warn('没有可用的无人机数据');
                select.innerHTML = '<option value="">暂无可用无人机</option>';
            }
        } catch (error) {
            console.error('加载无人机列表失败详情:', error);
            const select = document.getElementById('droneSelect');
            select.innerHTML = '<option value="">加载失败，请刷新重试</option>';
        }
    }

    function onDroneChange() {
        const select = document.getElementById('droneSelect');
        const droneInfo = document.getElementById('droneInfo');
        const droneStatusText = document.getElementById('droneStatusText');
        const voiceInputArea = document.getElementById('voiceInputArea');
        const commandInput = document.getElementById('commandText');
        const sendBtn = document.getElementById('sendBtn');

        if (select.value) {
            selectedDroneId = select.value;
            const selectedOption = select.options[select.selectedIndex];
            const droneName = selectedOption.dataset.name || '无人机-' + select.value;
            const status = selectedOption.dataset.status;

            droneInfo.style.display = 'block';
            droneStatusText.textContent = '✅ 已选择：' + droneName + '，可以开始操作';
            voiceInputArea.classList.remove('disabled-overlay');
            commandInput.disabled = false;
            sendBtn.disabled = false;
            commandInput.placeholder = '例如：起飞、降落、前进...';

            loadDroneOperations();
        } else {
            selectedDroneId = null;
            droneInfo.style.display = 'none';
            voiceInputArea.classList.add('disabled-overlay');
            commandInput.disabled = true;
            sendBtn.disabled = true;
            commandInput.placeholder = '请先选择无人机，然后输入文字指令...';
            document.getElementById('operationsList').innerHTML = '<p style="text-align: center; color: #999;">请先选择无人机...</p>';
        }
    }
</script>

</body>
</html>