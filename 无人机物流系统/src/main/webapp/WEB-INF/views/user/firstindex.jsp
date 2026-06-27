<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>用户中心 - 无人机货物运送系统</title>
    <!-- 简洁图标库 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
    <script src="https://cdn.bootcdn.net/ajax/libs/jquery/3.6.0/jquery.min.js"></script>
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

        /* 噪点背景层 - 细腻颗粒感 */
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

        /* 额外叠加一层更密集的噪点 */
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
        .header, .welcome-container, .drone-section, .enter-section {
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

        .logout {
            color: rgba(255, 255, 255, 0.95);
            text-decoration: none;
            padding: 6px 16px;
            border-radius: 30px;
            transition: all 0.2s;
            font-size: 14px;
            background: rgba(255, 255, 255, 0.2);
        }

        .logout:hover {
            background: rgba(255, 255, 255, 0.3);
            color: white;
        }

        /* 欢迎区域样式 */
        .welcome-container {
            max-width: 1400px;
            margin: 0 auto;
            padding: 0 32px;
            margin-top: 32px;
        }

        .welcome-text {
            font-size: 28px;
            font-weight: 600;
            color: #60a5fa;
            text-align: center;
            padding: 40px 20px;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            letter-spacing: 1px;
        }

        /* 无人机介绍区域 */
        .drone-section {
            max-width: 1400px;
            margin: 48px auto 0;
            padding: 0 32px;
        }

        .drone-title {
            font-size: 19px;
            font-weight: 600;
            color: #1d1d1f;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .drone-title i {
            font-size: 22px;
            color: #3b82f6;
        }

        .drone-grid {
            display: grid;
            grid-template-columns: repeat(4, 1fr);
            gap: 20px;
        }

        .drone-card {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 28px 16px;
            text-align: center;
            border: 1px solid rgba(233, 233, 239, 0.6);
            transition: all 0.2s;
            cursor: pointer;
        }

        .drone-card:hover {
            border-color: #3b82f6;
            transform: translateY(-3px);
            background: rgba(255, 255, 255, 0.96);
            box-shadow: 0 6px 16px rgba(0, 0, 0, 0.05);
        }

        .drone-icon {
            font-size: 48px;
            margin-bottom: 16px;
        }

        .drone-name {
            font-size: 16px;
            font-weight: 600;
            color: #1d1d1f;
            margin-bottom: 18px;
        }

        .drone-btn {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            border: none;
            padding: 8px 22px;
            border-radius: 36px;
            font-size: 13px;
            color: white;
            cursor: pointer;
            transition: all 0.2s;
            font-weight: 500;
        }

        .drone-btn:hover {
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
            transform: scale(1.02);
        }

        /* 进入功能首页区域 */
        .enter-section {
            text-align: center;
            margin: 64px auto 48px;
            padding: 0 32px;
        }

        .enter-link {
            display: inline-flex;
            align-items: center;
            gap: 10px;
            color: #3b82f6;
            font-size: 18px;
            font-weight: 500;
            text-decoration: none;
            padding: 12px 24px;
            border-radius: 30px;
            background: rgba(59, 130, 246, 0.1);
            transition: all 0.3s;
            cursor: pointer;
        }

        .enter-link:hover {
            background: rgba(59, 130, 246, 0.2);
            transform: translateX(5px);
            color: #2563eb;
        }

        .enter-link i {
            font-size: 18px;
            transition: transform 0.3s;
        }

        .enter-link:hover i {
            transform: translateX(5px);
        }

        /* 模态框 - 带半透效果 */
        .modal-overlay {
            display: none;
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            background: rgba(0, 0, 0, 0.45);
            backdrop-filter: blur(6px);
            z-index: 1000;
            justify-content: center;
            align-items: center;
            cursor: pointer;
        }

        .modal-overlay.active {
            display: flex;
        }

        .modal-container {
            background: rgba(255, 255, 255, 0.98);
            border-radius: 28px;
            max-width: 780px;
            width: 90%;
            max-height: 80vh;
            display: flex;
            flex-direction: column;
            overflow: hidden;
            cursor: default;
            animation: modalFade 0.2s ease;
            box-shadow: 0 20px 35px -12px rgba(0, 0, 0, 0.2);
        }

        @keyframes modalFade {
            from {
                opacity: 0;
                transform: scale(0.96);
            }
            to {
                opacity: 1;
                transform: scale(1);
            }
        }

        .modal-header {
            padding: 24px 28px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
            display: flex;
            justify-content: space-between;
            align-items: center;
            background: rgba(255, 255, 255, 0.96);
        }

        .modal-header h2 {
            font-size: 20px;
            font-weight: 600;
            color: #1d1d1f;
        }

        .close-modal {
            font-size: 24px;
            cursor: pointer;
            color: #86868b;
            transition: 0.2s;
            line-height: 1;
        }

        .close-modal:hover {
            color: #1d1d1f;
        }

        .modal-body {
            padding: 28px;
            overflow-y: auto;
            flex: 1;
            background: rgba(255, 255, 255, 0.96);
        }

        /* 表格样式 */
        .info-table {
            width: 100%;
            border-collapse: collapse;
            margin-bottom: 28px;
        }

        .info-table tr {
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }

        .info-table td {
            padding: 14px 0;
            font-size: 15px;
        }

        .info-table td:first-child {
            font-weight: 500;
            color: #6c6c70;
            width: 120px;
        }

        .info-table td:last-child {
            color: #1d1d1f;
        }

        .obstacle-title {
            font-weight: 600;
            font-size: 16px;
            color: #1d1d1f;
            margin: 18px 0 14px;
        }

        .obstacle-list {
            list-style: none;
            padding: 0;
        }

        .obstacle-list li {
            font-size: 14px;
            color: #6c6c70;
            padding: 8px 0;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .obstacle-list li i {
            color: #3b82f6;
            font-size: 13px;
        }

        /* 响应式 */
        @media (max-width: 1100px) {
            .drone-grid {
                gap: 16px;
            }
        }

        @media (max-width: 900px) {
            .drone-grid {
                grid-template-columns: repeat(2, 1fr);
            }
            .header {
                padding: 0 24px;
                height: 64px;
            }
        }

        @media (max-width: 600px) {
            .drone-grid {
                grid-template-columns: 1fr;
            }
            .header {
                padding: 0 16px;
            }
            .welcome-container {
                padding: 0 16px;
            }
            .welcome-text {
                font-size: 20px;
                padding: 30px 16px;
            }
        }
    </style>
</head>
<body>

<!-- 顶部导航 - 淡蓝色渐变 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <div class="user-area">
        <span class="username">${sessionScope.username}</span>
        <a href="${pageContext.request.contextPath}/logout" class="logout">退出登录</a>
    </div>
</div>

<!-- 欢迎区域 -->
<div class="welcome-container">
    <div class="welcome-text">
        欢迎使用无人机货物运送系统
    </div>
</div>

<!-- 无人机介绍区域 -->
<div class="drone-section">
    <div class="drone-title">
        <i class="fas fa-drone"></i> 无人机类型介绍
    </div>
    <div class="drone-grid">
        <div class="drone-card" onclick="openModal('type1')">
            <div class="drone-icon">🕊️</div>
            <div class="drone-name">轻型配送无人机</div>
            <button class="drone-btn" onclick="event.stopPropagation();openModal('type1')">查看详情</button>
        </div>
        <div class="drone-card" onclick="openModal('type2')">
            <div class="drone-icon">✈️</div>
            <div class="drone-name">中型配送无人机</div>
            <button class="drone-btn" onclick="event.stopPropagation();openModal('type2')">查看详情</button>
        </div>
        <div class="drone-card" onclick="openModal('type3')">
            <div class="drone-icon">🚀</div>
            <div class="drone-name">重型配送无人机</div>
            <button class="drone-btn" onclick="event.stopPropagation();openModal('type3')">查看详情</button>
        </div>
        <div class="drone-card" onclick="openModal('type4')">
            <div class="drone-icon">🛡️</div>
            <div class="drone-name">应急配送无人机</div>
            <button class="drone-btn" onclick="event.stopPropagation();openModal('type4')">查看详情</button>
        </div>
    </div>
</div>

<!-- 进入功能首页区域 -->
<div class="enter-section">
    <a href="${pageContext.request.contextPath}/user/index" class="enter-link">
        进入功能首页
        <i class="fas fa-arrow-right"></i>
    </a>
</div>

<!-- 模态框 - 无人机详情 -->
<div class="modal-overlay" id="droneModal">
    <div class="modal-container">
        <div class="modal-header">
            <h2 id="modalTitle">🚁 无人机详细介绍</h2>
            <span class="close-modal" id="closeModalBtn">&times;</span>
        </div>
        <div class="modal-body" id="modalContent"></div>
    </div>
</div>

<script>
    // 无人机数据
    const droneData = {
        'type1': {
            title: '轻型配送无人机（末端、同城、园区）',
            icon: '🕊️',
            specs: [
                { label: '载重', value: '1-30kg' },
                { label: '配送距离', value: '0-400km' },
                { label: '续航', value: '120-150 分钟' },
                { label: '飞行速度', value: '40-60 km/h' },
                { label: '适用货物', value: '外卖、药品、小件快递、文件' },
                { label: '起降方式', value: '垂直起降、全自动' }
            ],
            obstacle: {
                title: '避障配置',
                items: [
                    '六目视觉避障（前后左右上下）',
                    '基础激光雷达',
                    '白天、弱光避障',
                    '适合城市、园区、楼房环境'
                ]
            }
        },
        'type2': {
            title: '中型配送无人机（系统主力机型）',
            icon: '✈️',
            specs: [
                { label: '载重', value: '30-60 kg' },
                { label: '配送距离', value: '0-600km' },
                { label: '续航', value: '150-180 分钟' },
                { label: '飞行速度', value: '60-80 km/h' },
                { label: '适用货物', value: '生活用品、生鲜、医疗物资、乡镇物流' },
                { label: '划分依据', value: '中等载重 + 中等距离 + 均衡性能 + 强避障' }
            ],
            obstacle: {
                title: '避障配置（升级工业级）',
                items: [
                    '视觉 + 激光雷达 + 毫米波雷达三融合',
                    '360°全向立体避障',
                    '雨天、雾天、夜间均可避障',
                    '识别电线、山体、树木、建筑物',
                    '多机集群防撞'
                ]
            }
        },
        'type3': {
            title: '重型配送无人机（跨乡镇、山区、海岛）',
            icon: '🚀',
            specs: [
                { label: '载重', value: '60-100kg' },
                { label: '配送距离', value: '0-800 km' },
                { label: '续航', value: '180-210 分钟' },
                { label: '飞行速度', value: '70-90 km/h' },
                { label: '适用货物', value: '批量物资、商超补给、工程材料' },
                { label: '划分依据', value: '大载重 + 远距离 + 长续航 + 高端避障' }
            ],
            obstacle: {
                title: '避障配置（高级）',
                items: [
                    '双激光雷达 + 双毫米波雷达 + 多目视觉',
                    '远距离预识别（300-400 m）',
                    '峡谷、山体智能贴合飞行',
                    '强风自适应避障',
                    '自动备降、智能绕飞'
                ]
            }
        },
        'type4': {
            title: '应急型配送无人机（加急配送、救灾、大型物资）',
            icon: '🛡️',
            specs: [
                { label: '载重', value: '1-100 kg' },
                { label: '配送距离', value: '0-1000km（载重太大，距离略短）' },
                { label: '续航', value: '180-210 分钟' },
                { label: '飞行速度', value: '50-70 km/h' },
                { label: '适用货物', value: '救灾物资、大型设备、紧急补给' },
                { label: '划分依据', value: '超大载重 + 中远距离 + 最高安全 + 最强避障' }
            ],
            obstacle: {
                title: '避障 & 安全（最高级别）',
                items: [
                    '全传感器冗余（两套避障系统）',
                    'ADS-B 防空中相撞',
                    '整机降落伞',
                    '夜间、恶劣天气避障',
                    '山体、复杂地形自动航线'
                ]
            }
        }
    };

    // 打开模态框
    function openModal(type) {
        const data = droneData[type];
        if (!data) return;

        document.getElementById('modalTitle').innerHTML = data.icon + ' ' + data.title;

        // 生成规格表格
        let specsHtml = '<table class="info-table">';
        data.specs.forEach(function(spec) {
            specsHtml += '<tr><td class="label">' + spec.label + '</td><td>' + spec.value + '</td></tr>';
        });
        specsHtml += '</table>';

        // 生成避障列表
        let obstacleHtml = '<div class="obstacle-title">' + data.obstacle.title + '</div>';
        obstacleHtml += '<ul class="obstacle-list">';
        data.obstacle.items.forEach(function(item) {
            obstacleHtml += '<li><i class="fas fa-check-circle"></i> ' + item + '</li>';
        });
        obstacleHtml += '</ul>';

        const contentHtml = specsHtml + obstacleHtml;
        document.getElementById('modalContent').innerHTML = contentHtml;
        document.getElementById('droneModal').classList.add('active');
        document.body.style.overflow = 'hidden';
    }

    // 关闭模态框
    function closeModal() {
        document.getElementById('droneModal').classList.remove('active');
        document.body.style.overflow = '';
    }

    // 点击遮罩层关闭
    document.getElementById('droneModal').addEventListener('click', function(e) {
        if (e.target === this) {
            closeModal();
        }
    });

    // 点击关闭按钮
    document.getElementById('closeModalBtn').addEventListener('click', closeModal);

    // ESC 键关闭
    document.addEventListener('keydown', function(e) {
        if (e.key === 'Escape') {
            closeModal();
        }
    });
</script>

</body>
</html>
