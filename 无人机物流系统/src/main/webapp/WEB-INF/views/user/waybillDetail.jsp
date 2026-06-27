<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>运单详情 - 无人机货物运送系统</title>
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
        .detail-box {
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

        /* 详情容器 */
        .detail-box {
            max-width: 800px;
            margin: 32px auto;
            padding: 0 32px;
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

        /* 页面标题 */
        .detail-title {
            color: #1d1d1f;
            font-size: 24px;
            font-weight: 600;
            text-align: center;
            margin-bottom: 32px;
            padding-bottom: 20px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
        }

        .detail-title i {
            color: #3b82f6;
            font-size: 26px;
        }

        /* 详情行样式 */
        .row {
            margin: 20px 0;
            display: flex;
            align-items: center;
            padding: 16px 0;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }

        .row:last-child {
            border-bottom: none;
        }

        /* 标签样式 */
        .label {
            font-weight: 500;
            display: inline-block;
            width: 120px;
            color: #6c6c70;
            font-size: 14px;
        }

        /* 内容文本样式 */
        .content {
            color: #1d1d1f;
            font-size: 15px;
            flex: 1;
        }

        /* 状态标签样式 */
        .status-tag {
            display: inline-block;
            padding: 6px 14px;
            border-radius: 30px;
            font-size: 13px;
            font-weight: 500;
        }

        .status-pending { /* 待审核 */
            background-color: rgba(255, 193, 7, 0.15);
            color: #ff9800;
        }

        .status-scheduled { /* 已调度 */
            background-color: rgba(33, 150, 243, 0.15);
            color: #2196f3;
        }

        .status-delivering { /* 运送中 */
            background-color: rgba(76, 175, 80, 0.15);
            color: #4caf50;
        }

        .status-completed { /* 已完成 */
            background-color: rgba(33, 150, 243, 0.15);
            color: #2196f3;
        }

        .status-canceled { /* 已取消 */
            background-color: rgba(244, 67, 54, 0.15);
            color: #f44336;
        }

        .status-error { /* 异常 */
            background-color: rgba(233, 30, 99, 0.15);
            color: #e91e63;
        }

        /* 返回链接 */
        .back-link {
            text-align: center;
            margin-top: 32px;
            padding-top: 24px;
            border-top: 1px solid rgba(240, 240, 242, 0.8);
        }

        .back-link a {
            color: #3b82f6;
            text-decoration: none;
            font-weight: 500;
            transition: all 0.2s;
            display: inline-block;
            padding: 10px 24px;
            border-radius: 36px;
            border: 2px solid rgba(59, 130, 246, 0.3);
            background: rgba(255, 255, 255, 0.9);
        }

        .back-link a:hover {
            color: white;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            border-color: #3b82f6;
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }

        .back-link a i {
            margin-right: 6px;
            font-size: 14px;
            transition: transform 0.2s;
        }

        .back-link a:hover i {
            transform: translateX(-3px);
        }

        /* 强调文本（运单编号） */
        .highlight-text {
            color: #3b82f6;
            font-weight: 600;
            font-size: 15px;
        }
        /* 加急配送标识 */
        .urgent-badge {
            display: inline-block;
            padding: 6px 14px;
            border-radius: 30px;
            font-size: 13px;
            font-weight: 500;
            background-color: rgba(255, 71, 87, 0.15);
            color: #ff4757;
            margin-left: 12px;
            vertical-align: middle;
        }

        .urgent-badge::before {
            content: '\f06e';
            font-family: 'FontAwesome';
            margin-right: 6px;
            font-size: 12px;
        }

        .urgent-badge::after {
            content: '加急';
        }
    </style>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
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

<div class="detail-box">
    <div class="detail-card">
        <h2 class="detail-title">
            <i class="fas fa-file-text"></i> 运单详情
        </h2>

    <div class="row">
        <span class="label">运单编号：</span>
        <span class="content highlight-text">${waybill.waybillCode}</span>
    </div>

    <div class="row">
        <span class="label">货物名称：</span>
        <span class="content">${waybill.goodsName}</span>
    </div>

    <div class="row">
        <span class="label">货物重量：</span>
        <span class="content">${waybill.goodsWeight} kg</span>
    </div>

    <div class="row">
        <span class="label">出发地址：</span>
        <span class="content">${waybill.startAddress}</span>
    </div>

    <div class="row">
        <span class="label">目的地址：</span>
        <span class="content">${waybill.endAddress}</span>
    </div>

        <div class="row">
            <span class="label">运单状态：</span>
            <span class="content">
    <c:choose>
        <c:when test="${waybill.status == 0}">
            <span class="status-tag status-pending"><i class="fa fa-clock-o"></i> 待审核</span>
        </c:when>
        <c:when test="${waybill.status == 1}">
            <span class="status-tag status-scheduled"><i class="fa fa-map-marker"></i> 配送中</span>
        </c:when>
        <c:when test="${waybill.status == 2}">
            <span class="status-tag status-delivering"><i class="fa fa-truck"></i> 配送中</span>
        </c:when>
        <c:when test="${waybill.status == 3}">
            <span class="status-tag status-completed"><i class="fa fa-check-circle"></i> 已完成</span>
        </c:when>
        <c:when test="${waybill.status == 4}">
            <span class="status-tag status-canceled"><i class="fa fa-times-circle"></i> 已取消</span>
        </c:when>
        <c:otherwise>
            <span class="status-tag status-error"><i class="fa fa-exclamation-circle"></i> 异常</span>
        </c:otherwise>
    </c:choose>
    <c:if test="${waybill.isUrgent == 1}">
        <span class="urgent-badge"></span>
    </c:if>
</span>
        </div>

    <div class="row">
        <span class="label">创建时间：</span>
        <span class="content">${waybill.createTime}</span>
    </div>

        <!-- 返回链接 -->
        <div class="back-link">
            <a href="${pageContext.request.contextPath}/user/myWaybills">
                <i class="fas fa-arrow-left"></i> 返回我的运单
            </a>
        </div>
    </div>
</div>
</body>
</html>