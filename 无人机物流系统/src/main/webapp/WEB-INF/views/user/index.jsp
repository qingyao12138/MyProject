<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>用户中心 - 无人机货物运送系统</title>
  <%@ page contentType="text/html;charset=UTF-8" language="java" %>
  <%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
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
    .header, .container, .modal-overlay {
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

    /* 主容器 - 适中宽度 */
    .container {
      max-width: 1400px;
      margin: 32px auto;
      padding: 0 32px;
      display: grid;
      grid-template-columns: 300px 1fr;
      gap: 32px;
    }

    /* 左侧卡片 - 半透背景更融合噪点 */
    .sidebar-card {
      background: rgba(255, 255, 255, 0.92);
      backdrop-filter: blur(2px);
      border-radius: 24px;
      padding: 32px 24px;
      margin-bottom: 24px;
      border: 1px solid rgba(233, 233, 239, 0.6);
      transition: all 0.2s;
    }

    .avatar {
      width: 84px;
      height: 84px;
      margin: 0 auto 18px;
      background: rgba(245, 245, 247, 0.9);
      border-radius: 50%;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 40px;
      color: #3b82f6;
    }

    .username-large {
      font-size: 20px;
      font-weight: 600;
      text-align: center;
      color: #1d1d1f;
      margin-bottom: 8px;
    }

    .role-badge {
      font-size: 13px;
      text-align: center;
      color: #86868b;
      margin-bottom: 20px;
    }

    .phone-info {
      font-size: 14px;
      color: #86868b;
      text-align: center;
      padding-top: 20px;
      border-top: 1px solid rgba(240, 240, 242, 0.8);
    }

    .settings-btn {
      display: block;
      width: 100%;
      margin-top: 16px;
      padding: 10px 0;
      background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
      color: white;
      text-decoration: none;
      border-radius: 36px;
      font-size: 14px;
      font-weight: 500;
      text-align: center;
      transition: all 0.2s;
      box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
    }

    .settings-btn:hover {
      background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
      transform: translateY(-2px);
      box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
    }

    .company-title {
      font-size: 15px;
      font-weight: 600;
      color: #1d1d1f;
      margin-bottom: 18px;
      letter-spacing: 0.3px;
    }

    .company-info p {
      font-size: 14px;
      color: #6c6c70;
      margin-bottom: 10px;
      display: flex;
      align-items: center;
      gap: 10px;
    }

    .company-info i {
      width: 22px;
      color: #3b82f6;
      font-size: 14px;
    }

    /* 右侧内容卡片半透 */
    .welcome {
      background: rgba(255, 255, 255, 0.92);
      backdrop-filter: blur(2px);
      border-radius: 24px;
      padding: 24px 32px;
      margin-bottom: 28px;
      border: 1px solid rgba(233, 233, 239, 0.6);
      font-size: 24px;
      font-weight: 500;
      color: #1d1d1f;
    }

    .welcome span {
      color: #3b82f6;
    }

    /* 功能卡片网格 */
    .card-grid {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 24px;
      margin-bottom: 48px;
    }

    .card {
      background: rgba(255, 255, 255, 0.92);
      backdrop-filter: blur(2px);
      border-radius: 24px;
      padding: 32px 24px;
      text-align: center;
      transition: all 0.2s ease;
      border: 1px solid rgba(233, 233, 239, 0.6);
      cursor: pointer;
    }

    .card:hover {
      transform: translateY(-3px);
      border-color: rgba(59, 130, 246, 0.3);
      background: rgba(255, 255, 255, 0.96);
      box-shadow: 0 6px 16px rgba(0, 0, 0, 0.05);
    }

    .card .icon {
      width: 68px;
      height: 68px;
      margin: 0 auto 18px;
      background: rgba(245, 245, 247, 0.9);
      border-radius: 20px;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 32px;
      color: #3b82f6;
    }

    .card .card-title {
      font-size: 19px;
      font-weight: 600;
      color: #1d1d1f;
      margin-bottom: 10px;
    }

    .card .card-desc {
      font-size: 14px;
      color: #86868b;
      margin-bottom: 24px;
      line-height: 1.5;
    }

    .card .btn {
      display: inline-block;
      padding: 10px 28px;
      background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
      color: white;
      text-decoration: none;
      border-radius: 36px;
      font-size: 14px;
      font-weight: 500;
      transition: all 0.2s;
    }

    .card .btn:hover {
      background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
      transform: scale(1.02);
    }

    /* 无人机介绍区域 */
    .drone-section {
      margin-top: 12px;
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
      .container {
        padding: 0 24px;
        gap: 28px;
      }
      .card-grid {
        gap: 20px;
      }
    }

    @media (max-width: 900px) {
      .container {
        grid-template-columns: 1fr;
        gap: 24px;
      }
      .card-grid {
        grid-template-columns: 1fr;
      }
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
      .container {
        padding: 0 16px;
      }
      .welcome {
        font-size: 20px;
        padding: 20px 24px;
      }
      .card .card-title {
        font-size: 18px;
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
    <span class="username">${loginUser.username}</span>
    <a href="${pageContext.request.contextPath}/logout" class="logout">退出登录</a>
  </div>
</div>

<div class="container">
  <!-- 左侧栏 -->
  <div>
    <!-- 用户信息卡片 -->
    <div class="sidebar-card">
      <div class="avatar">
        <i class="fas fa-user"></i>
      </div>
      <div class="username-large">${loginUser.username}</div>
      <div class="role-badge">
        ${loginUser.roleName == 'USER' ? '普通用户' : loginUser.roleName}
      </div>
      <div class="phone-info">
        <i class="fas fa-phone"></i> ${loginUser.phone != null && loginUser.phone != '' ? loginUser.phone : '未填写'}
      </div>
      <a href="${pageContext.request.contextPath}/user/toEditInfo" class="settings-btn">
        <i class="fas fa-user-cog"></i> 个人设置
      </a>
    </div>

    <!-- 公司信息卡片 -->
    <div class="sidebar-card">
      <div class="company-title">公司介绍</div>
      <div class="company-info">
        <p><i class="fas fa-phone-alt"></i> 400-XXX-XXXX</p>
        <p><i class="fas fa-envelope"></i> service@drone-delivery.com</p>
        <p><i class="fas fa-map-marker-alt"></i> 国内无人机配送</p>
      </div>
    </div>
  </div>

  <!-- 右侧内容区 -->
  <div>

    <!-- 功能卡片 - 已统一 AI 卡片样式 -->
    <div class="card-grid">
      <!-- 已统一样式的 AI 智能推荐卡片 -->
      <div class="card">
        <div class="icon"><i class="fas fa-lightbulb"></i></div>
        <div class="card-title">AI 智能推荐</div>
        <div class="card-desc">根据货物推荐最优无人机</div>
        <a href="${pageContext.request.contextPath}/ai/recommendation" class="btn">获取方案</a>
      </div>
      <div class="card">
        <div class="icon"><i class="fas fa-file-upload"></i></div>
        <div class="card-title">提交新运单</div>
        <div class="card-desc">填写货物信息，提交运单等待审核</div>
        <a href="${pageContext.request.contextPath}/user/toSubmitWaybill" class="btn">立即提交</a>
      </div>
      <!-- 已统一样式的 AI 智能客服卡片 -->
      <div class="card">
        <div class="icon"><i class="fas fa-robot"></i></div>
        <div class="card-title">AI 智能客服</div>
        <div class="card-desc">24 小时在线解答运单问题</div>
        <a href="${pageContext.request.contextPath}/ai/customer-service" class="btn">立即咨询</a>
      </div>
      <div class="card">
        <div class="icon"><i class="fas fa-list-alt"></i></div>
        <div class="card-title">我的运单</div>
        <div class="card-desc">查看所有运单状态，管理运单</div>
        <a href="${pageContext.request.contextPath}/user/myWaybills" class="btn">查看运单</a>
      </div>
      <div class="card">
        <div class="icon"><i class="fas fa-comments"></i></div>
        <div class="card-title">众人评价</div>
        <div class="card-desc">查看其他用户的评价和反馈</div>
        <a href="${pageContext.request.contextPath}/user/toComments" class="btn">查看评价</a>
      </div>
      <div class="card">
        <div class="icon"><i class="fas fa-microphone"></i></div>
        <div class="card-title">AI 语音控制</div>
        <div class="card-desc">语音控制无人机</div>
        <a href="${pageContext.request.contextPath}/user/voiceControl" class="btn">开始使用</a>
      </div>
    </div>
  </div>
</div>

