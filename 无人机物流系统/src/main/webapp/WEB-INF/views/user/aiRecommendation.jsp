<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>AI 智能推荐</title>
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

        .recommendation-container {
            max-width: 760px;
            margin: 0 auto 20px auto;
            padding: 0;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            overflow: hidden;
            position: relative;
            z-index: 1;
            /* 拉长整个卡片 */
            min-height: calc(100vh - 0px);
            display: flex;
            flex-direction: column;
        }

        .rec-header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 18px 24px;
            display: flex;
            align-items: center;
            position: relative;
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
            position: absolute;
            left: 24px;
            top: 50%;
            transform: translateY(-50%);
        }

        .back-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            transform: translateY(-50%) translateX(-3px);
        }

        .header-center {
            width: 100%;
            text-align: center;
        }

        .rec-header h1 {
            margin: 0;
            font-size: 22px;
            font-weight: 600;
        }

        .rec-badge {
            display: inline-block;
            padding: 3px 12px;
            background: rgba(255,255,255,0.2);
            border-radius: 16px;
            font-size: 12px;
            margin-top: 6px;
        }

        .input-form {
            background: rgba(255, 255, 255, 0.6);
            padding: 24px;
        }

        .input-form h3 {
            color: #1d1d1f;
            font-size: 16px;
            font-weight: 600;
            margin-bottom: 20px;
        }

        .form-group {
            margin-bottom: 20px;
        }

        .form-group label {
            display: block;
            font-weight: 600;
            margin-bottom: 8px;
            color: #1d1d1f;
            font-size: 14px;
        }

        .form-group input,
        .form-group textarea {
            width: 100%;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            box-sizing: border-box;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.95);
        }

        .form-group input:focus,
        .form-group textarea:focus {
            border-color: rgba(59, 130, 246, 0.4);
            outline: none;
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .recommend-btn {
            width: 100%;
            padding: 14px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 25px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .recommend-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .recommend-btn:disabled {
            opacity: 0.5;
            cursor: not-allowed;
        }

        /* 让内容区域自动撑满 */
        .content-wrapper {
            flex: 1;
            display: flex;
            flex-direction: column;
        }

        .result-section {
            display: none;
            margin-top: 30px;
            padding: 0 24px 24px;
            flex: 1;
        }

        .result-card {
            background: rgba(255, 255, 255, 0.95);
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 16px;
            padding: 25px;
            margin-bottom: 20px;
        }

        .result-title {
            font-size: 18px;
            font-weight: 600;
            color: #3b82f6;
            margin-bottom: 15px;
            padding-bottom: 10px;
            border-bottom: 2px solid rgba(59, 130, 246, 0.2);
        }

        .recommendation-content {
            line-height: 1.8;
            color: #1d1d1f;
            white-space: pre-wrap;
            font-size: 14px;
        }

        .drone-types {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
            gap: 16px;
            margin-top: 20px;
        }

        .drone-type-card {
            padding: 20px;
            background: rgba(255, 255, 255, 0.9);
            border-radius: 16px;
            border: 2px solid rgba(59, 130, 246, 0.2);
            transition: transform 0.2s;
            position: relative;
        }

        .drone-type-card:hover {
            transform: translateY(-5px);
            box-shadow: 0 5px 15px rgba(59, 130, 246, 0.15);
        }

        .drone-type-card.recommended {
            border: 3px solid #3b82f6;
            box-shadow: 0 0 15px rgba(59, 130, 246, 0.3);
        }

        .drone-type-card h4 {
            color: #3b82f6;
            margin-bottom: 10px;
            font-size: 16px;
            font-weight: 600;
            padding-right: 70px;
        }

        .drone-type-card .specs {
            font-size: 13px;
            color: #6c6c70;
            margin: 10px 0;
            line-height: 1.6;
        }

        .recommended-badge {
            position: absolute;
            top: 12px;
            right: 12px;
            padding: 4px 16px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border-radius: 15px;
            font-size: 12px;
            font-weight: 600;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.3);
        }

        .loading-spinner {
            display: none;
            text-align: center;
            padding: 40px;
        }

        .spinner {
            border: 4px solid rgba(243, 243, 243, 0.8);
            border-top: 4px solid #3b82f6;
            border-radius: 50%;
            width: 50px;
            height: 50px;
            animation: spin 1s linear infinite;
            margin: 0 auto 20px;
        }

        @keyframes spin {
            0% { transform: rotate(0deg); }
            100% { transform: rotate(360deg); }
        }
    </style>
</head>
<body>

<div class="recommendation-container">
    <div class="rec-header">
        <button class="back-btn" onclick="window.location.href='${pageContext.request.contextPath}/user/index'" title="返回主页">
            <i class="fas fa-arrow-left"></i>
        </button>
        <div class="header-center">
            <h1><i class="fas fa-robot"></i> AI 智能推荐</h1>
            <div class="rec-badge">Powered by 阿里通义千问</div>
        </div>
    </div>

    <div class="content-wrapper">
        <div class="input-form">
            <h3>填写配送需求：</h3>

            <div class="form-group">
                <label>📦 货物重量 (kg)：</label>
                <input type="number" id="weight" step="0.01" min="0.1" max="100" placeholder="例如：25">
            </div>

            <div class="form-group">
                <label>🚁 起点地址：</label>
                <input type="text" id="startAddress" placeholder="例如：北京市朝阳区 XX 路 XX 号">
            </div>

            <div class="form-group">
                <label>🎯 终点地址：</label>
                <input type="text" id="endAddress" placeholder="例如：上海市浦东新区 XX 路 XX 号">
            </div>

            <div class="form-group">
                <label>📝 特殊要求（可选）：</label>
                <textarea id="specialRequirements" rows="3" placeholder="例如：需要冷链运输、易碎品轻拿轻放、加急运输等"></textarea>
            </div>

            <button class="recommend-btn" onclick="getRecommendation()" id="recommendBtn">
                ✨ 获取 AI 推荐方案
            </button>
        </div>

        <div class="loading-spinner" id="loadingSpinner">
            <div class="spinner"></div>
            <p>AI 正在分析您的需求，生成最优方案...</p>
        </div>

        <div class="result-section" id="resultSection">
            <div class="result-card">
                <div class="result-title">🤖 AI 推荐方案</div>
                <div class="recommendation-content" id="recommendationContent">
                </div>
            </div>

            <div class="drone-types">
                <div class="drone-type-card" data-type="轻型">
                    <h4>🕊️ 轻型配送无人机</h4>
                    <div class="specs">
                        <strong>载重:</strong> 0-30kg<br>
                        <strong>配送距离:</strong> 0-400km<br>
                        <strong>适用:</strong> 外卖、药品、小件快递、文件
                    </div>
                </div>

                <div class="drone-type-card" data-type="中型">
                    <h4>✈️ 中型配送无人机</h4>
                    <div class="specs">
                        <strong>载重:</strong> 30-60kg<br>
                        <strong>配送距离:</strong> 0-600km<br>
                        <strong>适用:</strong> 生活用品、生鲜、医疗物资
                    </div>
                </div>

                <div class="drone-type-card" data-type="重型">
                    <h4>🚀 重型配送无人机</h4>
                    <div class="specs">
                        <strong>载重:</strong> 60-100kg<br>
                        <strong>配送距离:</strong> 0-800km<br>
                        <strong>适用:</strong> 批量物资、商超补给、工程材料
                    </div>
                </div>

                <div class="drone-type-card" data-type="应急型">
                    <h4>🛡️ 应急型配送无人机</h4>
                    <div class="specs">
                        <strong>载重:</strong> 1-100kg<br>
                        <strong>配送距离:</strong> 0-1000km<br>
                        <strong>适用:</strong> 救灾物资、大型设备、紧急补给
                    </div>
                </div>
            </div>
        </div>
    </div>
</div>

<script>
    const recommendBtn = document.getElementById('recommendBtn');
    const loadingSpinner = document.getElementById('loadingSpinner');
    const resultSection = document.getElementById('resultSection');

    async function getRecommendation() {
        const weight = document.getElementById('weight').value;
        const startAddress = document.getElementById('startAddress').value.trim();
        const endAddress = document.getElementById('endAddress').value.trim();

        if (!weight || !startAddress || !endAddress) {
            alert('请填写完整的配送信息！');
            return;
        }

        if (weight <= 0 || weight > 100) {
            alert('货物重量必须在 0.1-100kg 之间！');
            return;
        }

        recommendBtn.disabled = true;
        loadingSpinner.style.display = 'block';
        resultSection.style.display = 'none';

        try {
            const formData = new FormData();
            formData.append('weight', weight);
            formData.append('startAddress', startAddress);
            formData.append('endAddress', endAddress);

            const response = await fetch('${pageContext.request.contextPath}/ai/recommend-drone', {
                method: 'POST',
                body: formData
            });

            const result = await response.json();
            loadingSpinner.style.display = 'none';
            recommendBtn.disabled = false;

            if (result.success) {
                displayRecommendation(result.recommendation);
            } else {
                alert('推荐失败：' + (result.message || '未知错误'));
            }
        } catch (error) {
            loadingSpinner.style.display = 'none';
            recommendBtn.disabled = false;
            alert('推荐请求失败：' + error.message);
        }
    }

    function displayRecommendation(content) {
        resultSection.style.display = 'block';
        document.getElementById('recommendationContent').textContent = content;

        setTimeout(() => {
            highlightRecommendedType(content);
        }, 500);
    }

    function highlightRecommendedType(content) {
        const cards = document.querySelectorAll('.drone-type-card');

        cards.forEach(card => {
            card.classList.remove('recommended');
            const badge = card.querySelector('.recommended-badge');
            if (badge) badge.remove();
        });

        const recommendedTypes = [];

        const typeKeywords = ['应急型', '重型', '中型', '轻型'];
        const patterns = [
            { regex: /推荐.*?(应急型).*?无人机/g, type: '应急型' },
            { regex: /推荐.*?(重型).*?无人机/g, type: '重型' },
            { regex: /推荐.*?(中型).*?无人机/g, type: '中型' },
            { regex: /推荐.*?(轻型).*?无人机/g, type: '轻型' },
            { regex: /首选.*?(应急型)/g, type: '应急型' },
            { regex: /首选.*?(重型)/g, type: '重型' },
            { regex: /首选.*?(中型)/g, type: '中型' },
            { regex: /首选.*?(轻型)/g, type: '轻型' },
            { regex: /建议使用.*?(应急型)/g, type: '应急型' },
            { regex: /建议使用.*?(重型)/g, type: '重型' },
            { regex: /建议使用.*?(中型)/g, type: '中型' },
            { regex: /建议使用.*?(轻型)/g, type: '轻型' }
        ];

        for (const pattern of patterns) {
            const matches = content.match(pattern.regex);
            if (matches && matches.length > 0) {
                if (!recommendedTypes.includes(pattern.type)) {
                    recommendedTypes.push(pattern.type);
                }
            }
        }

        if (recommendedTypes.length === 0) {
            const lastLineMatch = content.match(/因此推荐使用.*?((?:应急型|重型|中型|轻型)[^，,。.])/);
            if (lastLineMatch) {
                const types = lastLineMatch[1].match(/(应急型|重型|中型|轻型)/g);
                if (types) {
                    types.forEach(t => {
                        if (!recommendedTypes.includes(t)) {
                            recommendedTypes.push(t);
                        }
                    });
                }
            }
        }

        if (recommendedTypes.length === 0) {
            typeKeywords.forEach(type => {
                if (content.includes(type) && !recommendedTypes.includes(type)) {
                    recommendedTypes.push(type);
                }
            });
        }

        recommendedTypes.forEach(recType => {
            cards.forEach(card => {
                if (card.dataset.type === recType) {
                    card.classList.add('recommended');
                    if (!card.querySelector('.recommended-badge')) {
                        const badge = document.createElement('span');
                        badge.className = 'recommended-badge';
                        badge.textContent = '推荐';
                        card.querySelector('h4').appendChild(badge);
                    }
                }
            });
        });
    }
</script>

</body>
</html>