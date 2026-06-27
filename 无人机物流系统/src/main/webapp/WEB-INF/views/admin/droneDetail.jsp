<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>无人机详情 - 无人机货物运送系统</title>
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            background: #f5f5f7;
            min-height: 100vh;
            margin: 0;
            padding: 0;
            position: relative;
            padding-top: 68px; /* 为固定导航栏留出空间 */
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
            radial-gradient(circle at 75% 85%, rgba(0, 0, 0, 0.015) 1px, transparent 1px);
            background-size: 40px 40px, 35px 35px;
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

        /* 主容器 */
        .container {
            max-width: 1800px;
            margin: 32px auto;
            padding: 0 32px;
        }

        /* 页面标题 */
        .page-title {
            font-size: 24px;
            color: #1d1d1f;
            font-weight: 600;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .page-title i {
            color: #3b82f6;
            font-size: 26px;
        }

        /* 详情卡片 */
        .detail-card {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 40px;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
        }
        /* 详情项样式 */
        .detail-grid {
            display: grid;
            grid-template-columns: repeat(2, 1fr);
            gap: 28px;
            margin-bottom: 32px;
        }
        .detail-item {
            display: flex;
            flex-direction: column;
        }
        .detail-label {
            font-size: 14px;
            color: #6c6c70;
            margin-bottom: 10px;
            display: flex;
            align-items: center;
            font-weight: 500;
        }
        .detail-label i {
            color: #3b82f6;
            margin-right: 8px;
            font-size: 16px;
        }
        .detail-value {
            font-size: 15px;
            color: #1d1d1f;
            font-weight: 500;
            padding: 14px 18px;
            background: rgba(245, 245, 247, 0.5);
            border-radius: 12px;
            border: 1px solid rgba(240, 240, 242, 0.6);
            transition: all 0.2s;
        }
        .detail-value:hover {
            background: rgba(245, 245, 247, 0.8);
            border-color: rgba(59, 130, 246, 0.3);
        }
        /* 状态样式 */
        .status-0 { color: #10b981; font-weight: 600; }
        .status-1 { color: #3b82f6; font-weight: 600; }
        .status-2 { color: #ef4444; font-weight: 600; }
        .status-3 { color: #f59e0b; font-weight: 600; }
        .status-9 { color: #6c6c70; font-weight: 600; }

        /* 特殊值样式 */
        .value-highlight {
            color: #10b981;
            font-weight: 600;
        }
        /* 返回按钮样式 */
        .back-btn {
            display: inline-block;
            margin-top: 24px;
            padding: 12px 24px;
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
            text-decoration: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            border: 2px solid rgba(233, 233, 239, 0.6);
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
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<!-- 主体内容 -->
<div class="container">
    <div class="page-title">
        <i class="fa fa-plane"></i> 无人机实时信息详情
    </div>

    <div class="detail-card">
        <div class="detail-grid">
        <div class="detail-item">
            <div class="detail-label">
                <i class="fa fa-id-card-o"></i> 无人机ID
            </div>
            <div class="detail-value">${drone.id}</div>
        </div>

        <div class="detail-item">
            <div class="detail-label">
                <i class="fa fa-barcode"></i> 无人机编号
            </div>
            <div class="detail-value">${drone.droneCode}</div>
        </div>

        <div class="detail-item">
            <div class="detail-label">
                <i class="fa fa-tasks"></i> 状态
            </div>
            <div class="detail-value">
                <c:choose>
                    <c:when test="${drone.status == 0}">
                        <span class="status-0"><i class="fa fa-check-circle"></i> 空闲</span>
                    </c:when>
                    <c:when test="${drone.status == 1}">
                        <span class="status-1"><i class="fa fa-spinner fa-spin"></i> 忙碌</span>
                    </c:when>
                    <c:when test="${drone.status == 2}">
                        <span class="status-2"><i class="fa fa-exclamation-triangle"></i> 故障</span>
                    </c:when>
                    <c:when test="${drone.status == 3}">
                        <span class="status-3"><i class="fa fa-wrench"></i> 维护</span>
                    </c:when>
                    <c:otherwise>
                        <span class="status-9"><i class="fa fa-question-circle"></i> 未知</span>
                    </c:otherwise>
                </c:choose>
            </div>
        </div>


        <div class="detail-item">
            <div class="detail-label">
                <i class="fa fa-battery-three-quarters"></i> 剩余电量
            </div>
            <div class="detail-value">
                <span class="value-highlight">${drone.remainingPower}%</span>
            </div>
        </div>

        <div class="detail-item">
            <div class="detail-label">
                <i class="fa fa-balance-scale"></i> 最大载重
            </div>
            <div class="detail-value">${drone.maxLoad}kg</div>
        </div>

        <div class="detail-item">
            <div class="detail-label">
                <i class="fa fa-road"></i> 剩余航程
            </div>
            <div class="detail-value">
                <span class="value-highlight">${drone.remainingDistance}km</span>
            </div>
        </div>

        <div class="detail-item" style="grid-column: span 2;">
            <div class="detail-label">
                <i class="fa fa-clock-o"></i> 位置更新时间
            </div>
            <div class="detail-value">${drone.updateTime}</div>
        </div>
        </div>
    </div>

    <!-- 返回按钮 -->
    <a href="${pageContext.request.contextPath}/admin/allDrones" class="back-btn">
        <i class="fa fa-arrow-left"></i> 返回首页
    </a>
</div>
</body>
</html>