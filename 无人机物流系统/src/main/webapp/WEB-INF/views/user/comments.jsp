<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>众人评价 - 无人机货物运送系统</title>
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

        .header, .container {
            position: relative;
            z-index: 1;
        }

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

        .container {
            max-width: 1200px;
            margin: 32px auto;
            padding: 0 32px;
        }

        .back-btn {
            display: inline-block;
            margin-bottom: 24px;
            color: #3b82f6;
            text-decoration: none;
            font-size: 14px;
            transition: all 0.2s;
        }

        .back-btn:hover {
            color: #2563eb;
        }

        .back-btn i {
            margin-right: 6px;
        }

        .comments-section {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 32px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .comments-header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 24px;
        }

        .comments-title {
            font-size: 24px;
            font-weight: 600;
            color: #1d1d1f;
            display: flex;
            align-items: center;
            gap: 12px;
        }

        .comments-title i {
            font-size: 28px;
            color: #3b82f6;
        }

        /* 🔧 优化后的发布评价按钮样式（PC+移动端全局生效） */
        .add-comment-btn {
            padding: 10px 24px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 24px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.3s ease;
            display: inline-flex;
            align-items: center;
            gap: 8px;
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.2);
        }

        .add-comment-btn:hover {
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
            transform: translateY(-2px);
            box-shadow: 0 6px 16px rgba(59, 130, 246, 0.35);
        }

        .add-comment-btn:active {
            transform: translateY(0);
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.25);
        }

        .add-comment-btn i {
            font-size: 14px;
        }

        .rating-filter {
            display: flex;
            align-items: center;
            gap: 12px;
            margin-bottom: 32px;
            flex-wrap: wrap;
        }

        .filter-label {
            font-size: 14px;
            color: #86868b;
            font-weight: 500;
        }

        .filter-btn {
            padding: 8px 16px;
            background: rgba(245, 245, 247, 0.8);
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 20px;
            font-size: 13px;
            color: #6c6c70;
            cursor: pointer;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 4px;
            text-decoration: none;
        }

        .filter-btn:hover {
            background: rgba(59, 130, 246, 0.1);
            border-color: rgba(59, 130, 246, 0.3);
        }

        .filter-btn.active {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border-color: transparent;
        }

        .filter-btn i {
            font-size: 12px;
        }

        .search-area {
            display: flex;
            align-items: center;
            gap: 12px;
            margin-bottom: 24px;
            flex-wrap: wrap;
        }

        .search-input {
            flex: 1;
            min-width: 200px;
            padding: 10px 16px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 20px;
            font-size: 14px;
            background: rgba(255, 255, 255, 0.8);
            transition: all 0.2s;
            outline: none;
        }

        .search-input:focus {
            border-color: #3b82f6;
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
        }

        .search-btn {
            padding: 10px 24px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 20px;
            font-size: 14px;
            cursor: pointer;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 6px;
        }

        .search-btn:hover {
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }

        /* ✅ 优化后的清除按钮样式（和整体风格统一） */
        .clear-search-btn {
            padding: 10px 20px;
            background: rgba(245, 245, 247, 0.8);
            color: #6c6c70;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 20px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            display: none;
            align-items: center;
            gap: 6px;
        }

        .clear-search-btn:hover {
            background: rgba(233, 233, 239, 0.8);
            border-color: rgba(59, 130, 246, 0.3);
            color: #3b82f6;
        }

        .clear-search-btn:active {
            transform: translateY(1px);
            box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
        }

        .my-comments-filter {
            display: flex;
            align-items: center;
            gap: 8px;
            padding: 10px 16px;
            background: rgba(255, 255, 255, 0.8);
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 20px;
            cursor: pointer;
            transition: all 0.2s;
            user-select: none;
        }

        .my-comments-filter:hover {
            background: rgba(59, 130, 246, 0.1);
            border-color: rgba(59, 130, 246, 0.3);
        }

        .my-comments-filter input[type="checkbox"] {
            width: 16px;
            height: 16px;
            cursor: pointer;
            accent-color: #3b82f6;
        }

        .my-comments-filter label {
            font-size: 14px;
            color: #6c6c70;
            cursor: pointer;
            font-weight: 500;
        }

        .comments-list {
            display: flex;
            flex-direction: column;
            gap: 16px;
        }

        .comment-card {
            background: rgba(255, 255, 255, 0.6);
            border-radius: 16px;
            padding: 20px;
            border: 1px solid rgba(233, 233, 239, 0.4);
            transition: all 0.2s;
        }

        .comment-card:hover {
            background: rgba(255, 255, 255, 0.8);
            border-color: rgba(59, 130, 246, 0.2);
        }

        .comment-header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 12px;
        }

        .comment-user {
            display: flex;
            align-items: center;
            gap: 12px;
        }

        .comment-avatar {
            width: 40px;
            height: 40px;
            background: rgba(245, 245, 247, 0.9);
            border-radius: 50%;
            display: flex;
            align-items: center;
            justify-content: center;
            font-size: 18px;
            color: #3b82f6;
        }

        .comment-username {
            font-size: 15px;
            font-weight: 600;
            color: #1d1d1f;
        }

        .comment-rating {
            display: flex;
            gap: 2px;
        }

        .comment-rating i {
            font-size: 14px;
            color: #fbbf24;
        }

        .comment-content {
            font-size: 14px;
            color: #6c6c70;
            line-height: 1.6;
            margin-bottom: 12px;
        }

        .comment-footer {
            display: flex;
            justify-content: space-between;
            align-items: center;
            font-size: 12px;
            color: #86868b;
        }

        .comment-time {
            color: #86868b;
        }

        .reply-btn {
            background: none;
            border: none;
            color: #3b82f6;
            cursor: pointer;
            font-size: 13px;
            padding: 4px 12px;
            border-radius: 12px;
            transition: all 0.2s;
        }

        .reply-btn:hover {
            background: rgba(59, 130, 246, 0.1);
        }

        .reply-section {
            margin-top: 12px;
            padding-top: 12px;
            border-top: 1px solid rgba(233, 233, 239, 0.4);
        }

        .reply-content {
            background: rgba(245, 245, 247, 0.5);
            padding: 12px;
            border-radius: 12px;
            font-size: 13px;
            color: #6c6c70;
            line-height: 1.6;
        }

        .reply-input-area {
            margin-top: 12px;
            display: none;
        }

        .reply-input-area.active {
            display: block;
        }

        .reply-textarea {
            width: 100%;
            padding: 10px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 12px;
            font-size: 13px;
            font-family: inherit;
            resize: vertical;
            min-height: 60px;
            background: rgba(255, 255, 255, 0.8);
        }

        .reply-actions {
            display: flex;
            gap: 8px;
            margin-top: 8px;
            justify-content: flex-end;
        }

        .reply-submit {
            padding: 6px 16px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 16px;
            font-size: 13px;
            cursor: pointer;
            transition: all 0.2s;
        }

        .reply-submit:hover {
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .reply-cancel {
            padding: 6px 16px;
            background: rgba(245, 245, 247, 0.8);
            color: #6c6c70;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 16px;
            font-size: 13px;
            cursor: pointer;
            transition: all 0.2s;
        }

        .reply-cancel:hover {
            background: rgba(233, 233, 239, 0.6);
        }

        /* 发布评价模态框样式 */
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
            max-width: 600px;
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

        .form-group {
            margin-bottom: 24px;
        }

        .form-label {
            display: block;
            font-size: 14px;
            font-weight: 600;
            color: #1d1d1f;
            margin-bottom: 10px;
        }

        .form-select {
            width: 100%;
            padding: 10px 14px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 12px;
            font-size: 14px;
            background: white;
            color: #1d1d1f;
            outline: none;
            transition: all 0.2s;
        }

        .form-select:focus {
            border-color: #3b82f6;
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
        }

        .star-rating {
            display: flex;
            flex-direction: row-reverse;
            justify-content: flex-end;
            gap: 8px;
        }

        .star-rating input {
            display: none;
        }

        .star-rating label {
            font-size: 32px;
            color: rgba(233, 233, 239, 0.6);
            cursor: pointer;
            transition: all 0.2s;
        }

        .star-rating label:hover,
        .star-rating label:hover ~ label,
        .star-rating input:checked ~ label {
            color: #fbbf24;
        }

        .form-textarea {
            width: 100%;
            padding: 12px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 12px;
            font-size: 14px;
            font-family: inherit;
            resize: vertical;
            outline: none;
            transition: all 0.2s;
        }

        .form-textarea:focus {
            border-color: #3b82f6;
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
        }

        .form-actions {
            display: flex;
            gap: 12px;
            justify-content: flex-end;
            margin-top: 28px;
        }

        .btn-cancel {
            padding: 10px 24px;
            background: rgba(245, 245, 247, 0.8);
            color: #6c6c70;
            border: 1px solid rgba(233, 233, 239, 0.6);
            border-radius: 16px;
            font-size: 14px;
            cursor: pointer;
            transition: all 0.2s;
        }

        .btn-cancel:hover {
            background: rgba(233, 233, 239, 0.6);
        }

        .btn-submit {
            padding: 10px 24px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 16px;
            font-size: 14px;
            cursor: pointer;
            transition: all 0.2s;
        }

        .btn-submit:hover {
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }

        /* ✅ 新增Toast轻提示样式 */
        .toast {
            position: fixed;
            top: 80px;
            left: 50%;
            transform: translateX(-50%) translateY(-100px);
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 12px 24px;
            border-radius: 12px;
            font-size: 14px;
            font-weight: 500;
            z-index: 9999;
            opacity: 0;
            transition: all 0.3s ease;
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .toast.show {
            opacity: 1;
            transform: translateX(-50%) translateY(0);
        }

        .toast i {
            font-size: 16px;
        }

        @media (max-width: 768px) {
            .header {
                padding: 0 24px;
                height: 64px;
            }

            .container {
                padding: 0 24px;
                margin: 24px auto;
            }

            .comments-section {
                background: rgba(255, 255, 255, 0.92);
                backdrop-filter: blur(2px);
                border-radius: 24px;
                padding: 32px;
                border: 1px solid rgba(233, 233, 239, 0.6);
            }

            .comments-title {
                font-size: 20px;
            }

            /* 移动端按钮样式保持一致，仅微调大小适配屏幕 */
            .add-comment-btn {
                padding: 8px 20px;
                font-size: 13px;
            }

            .search-area {
                flex-direction: column;
                align-items: stretch;
            }

            .search-input {
                min-width: 100%;
            }

            .search-btn {
                padding: 10px 24px;
                background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
                color: white;
                border: none;
                border-radius: 20px;
                font-size: 14px;
                cursor: pointer;
                transition: all 0.2s;
                display: flex;
                align-items: center;
                gap: 6px;
            }

            .search-btn:hover {
                background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
                transform: translateY(-2px);
                box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            }

            /* 移动端清除按钮样式适配 */
            .clear-search-btn {
                padding: 10px 20px;
                font-size: 14px;
                width: 100%;
                justify-content: center;
            }

            .my-comments-filter {
                width: 100%;
                justify-content: center;
            }

            /* 移动端Toast适配 */
            .toast {
                top: 70px;
                width: 90%;
                max-width: 350px;
                text-align: center;
                justify-content: center;
            }
        }
    </style>
</head>
<body>

<!-- 顶部导航 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <div class="user-area">
        <span class="username">${loginUser.username}</span>
        <a href="${pageContext.request.contextPath}/user/index" class="logout">返回首页</a>
    </div>
</div>

<div class="container">

    <div class="comments-section">
        <div class="comments-header">
            <div class="comments-title">
                <i class="fas fa-comments"></i> 众人评价
            </div>
            <button class="add-comment-btn" onclick="showAddCommentModal()">
                <i class="fas fa-plus-circle"></i> 发布评价
            </button>
        </div>
        <!-- 搜索区域 -->
        <div class="search-area">
            <input type="text"
                   id="searchInput"
                   class="search-input"
                   placeholder="搜索用户名、评价内容、货物名称..."
                   value="<c:out value='${currentKeyword}' default='' />"
                   onkeypress="if(event.keyCode===13) searchComments()">
            <button class="search-btn" onclick="searchComments()">
                <i class="fas fa-search"></i> 搜索
            </button>
            <button class="clear-search-btn" id="clearSearchBtn" onclick="clearSearch()">
                <i class="fas fa-times"></i> 清除
            </button>
            <div class="my-comments-filter">
                <input type="checkbox" id="onlyMyCheckbox" ${currentOnlyMy == true ? 'checked' : ''} onchange="toggleMyComments()">
                <label for="onlyMyCheckbox">只看我的</label>
            </div>
        </div>

        <!-- 星级筛选 -->
        <div class="rating-filter">
            <span class="filter-label">筛选：</span>
            <c:set var="hasKeyword" value="${not empty currentKeyword}" />
            <c:set var="hasOnlyMy" value="${currentOnlyMy == true}" />

            <c:set var="allUrl" value="${pageContext.request.contextPath}/user/toComments" />
            <c:choose>
                <c:when test="${hasKeyword && hasOnlyMy}">
                    <c:set var="allUrl" value="${allUrl}?keyword=${currentKeyword}&onlyMy=true" />
                </c:when>
                <c:when test="${hasKeyword}">
                    <c:set var="allUrl" value="${allUrl}?keyword=${currentKeyword}" />
                </c:when>
                <c:when test="${hasOnlyMy}">
                    <c:set var="allUrl" value="${allUrl}?onlyMy=true" />
                </c:when>
            </c:choose>

            <a href="${allUrl}"
               class="filter-btn ${empty param.rating && !hasKeyword && !hasOnlyMy ? 'active' : ''}">全部</a>

            <c:set var="url5" value="${pageContext.request.contextPath}/user/toComments?rating=5" />
            <c:if test="${hasKeyword}"><c:set var="url5" value="${url5}&keyword=${currentKeyword}" /></c:if>
            <c:if test="${hasOnlyMy}"><c:set var="url5" value="${url5}&onlyMy=true" /></c:if>
            <a href="${url5}" class="filter-btn ${param.rating == '5' ? 'active' : ''}">
                <i class="fas fa-star"></i><i class="fas fa-star"></i><i class="fas fa-star"></i><i class="fas fa-star"></i><i class="fas fa-star"></i>
            </a>

            <c:set var="url4" value="${pageContext.request.contextPath}/user/toComments?rating=4" />
            <c:if test="${hasKeyword}"><c:set var="url4" value="${url4}&keyword=${currentKeyword}" /></c:if>
            <c:if test="${hasOnlyMy}"><c:set var="url4" value="${url4}&onlyMy=true" /></c:if>
            <a href="${url4}" class="filter-btn ${param.rating == '4' ? 'active' : ''}">
                <i class="fas fa-star"></i><i class="fas fa-star"></i><i class="fas fa-star"></i><i class="fas fa-star"></i>
            </a>

            <c:set var="url3" value="${pageContext.request.contextPath}/user/toComments?rating=3" />
            <c:if test="${hasKeyword}"><c:set var="url3" value="${url3}&keyword=${currentKeyword}" /></c:if>
            <c:if test="${hasOnlyMy}"><c:set var="url3" value="${url3}&onlyMy=true" /></c:if>
            <a href="${url3}" class="filter-btn ${param.rating == '3' ? 'active' : ''}">
                <i class="fas fa-star"></i><i class="fas fa-star"></i><i class="fas fa-star"></i>
            </a>

            <c:set var="url2" value="${pageContext.request.contextPath}/user/toComments?rating=2" />
            <c:if test="${hasKeyword}"><c:set var="url2" value="${url2}&keyword=${currentKeyword}" /></c:if>
            <c:if test="${hasOnlyMy}"><c:set var="url2" value="${url2}&onlyMy=true" /></c:if>
            <a href="${url2}" class="filter-btn ${param.rating == '2' ? 'active' : ''}">
                <i class="fas fa-star"></i><i class="fas fa-star"></i>
            </a>

            <c:set var="url1" value="${pageContext.request.contextPath}/user/toComments?rating=1" />
            <c:if test="${hasKeyword}"><c:set var="url1" value="${url1}&keyword=${currentKeyword}" /></c:if>
            <c:if test="${hasOnlyMy}"><c:set var="url1" value="${url1}&onlyMy=true" /></c:if>
            <a href="${url1}" class="filter-btn ${param.rating == '1' ? 'active' : ''}">
                <i class="fas fa-star"></i>
            </a>
        </div>



        <!-- 评价列表 -->
        <div class="comments-list">
            <c:choose>
                <c:when test="${empty comments}">
                    <div class="empty-comments">
                        <i class="fas fa-comments"></i>
                        <c:choose>
                            <c:when test="${not empty currentKeyword || currentOnlyMy == true}">
                                <p>暂无符合条件的评论</p>
                            </c:when>
                            <c:otherwise>
                                <p>暂无评价，快来成为第一个评价的人吧！</p>
                            </c:otherwise>
                        </c:choose>
                    </div>
                </c:when>
                <c:otherwise>
                    <c:forEach var="comment" items="${comments}">
                        <div class="comment-card">
                            <div class="comment-header">
                                <div class="comment-user">
                                    <div class="comment-avatar">
                                        <i class="fas fa-user"></i>
                                    </div>
                                    <div>
                                        <span class="comment-username">${comment.username}</span>
                                        <c:if test="${not empty comment.goodsName}">
                                            <div style="font-size: 12px; color: #86868b; margin-top: 4px;">
                                                <i class="fas fa-box"></i>运送了：${comment.goodsName}
                                            </div>
                                        </c:if>
                                    </div>
                                </div>
                                <div class="comment-rating">
                                    <c:forEach begin="1" end="5" var="star">
                                        <c:choose>
                                            <c:when test="${star <= comment.rating}">
                                                <i class="fas fa-star"></i>
                                            </c:when>
                                            <c:otherwise>
                                                <i class="far fa-star"></i>
                                            </c:otherwise>
                                        </c:choose>
                                    </c:forEach>
                                </div>
                            </div>
                            <div class="comment-content">
                                    ${comment.content}
                            </div>
                            <div class="comment-footer">
                                <span class="comment-time">${comment.createTime}</span>
                                <button class="reply-btn" onclick="toggleReply(${comment.id})">
                                    <i class="fas fa-reply"></i> 回复
                                </button>
                            </div>
                            <c:if test="${not empty comment.replyContent}">
                                <div class="reply-section">
                                    <div class="reply-content">
                                        <strong><i class="fas fa-reply"></i> ${comment.replyUsername}：</strong>
                                            ${comment.replyContent}
                                    </div>
                                </div>
                            </c:if>
                            <div class="reply-input-area" id="replyArea${comment.id}">
                                <textarea class="reply-textarea" id="replyText${comment.id}" placeholder="写下你的回复..."></textarea>
                                <div class="reply-actions">
                                    <button class="reply-cancel" onclick="toggleReply(${comment.id})">取消</button>
                                    <button class="reply-submit" onclick="submitReply(${comment.id})">提交回复</button>
                                </div>
                            </div>
                        </div>

                    </c:forEach>
                </c:otherwise>
            </c:choose>
        </div>
    </div>
</div>

<!-- 发布评价模态框 -->
<div class="modal-overlay" id="addCommentModal">
    <div class="modal-container">
        <div class="modal-header">
            <h2><i class="fas fa-edit"></i> 发布评价</h2>
            <span class="close-modal" onclick="closeAddCommentModal()">&times;</span>
        </div>
        <div class="modal-body">
            <div class="form-group">
                <label class="form-label">选择运单</label>
                <select id="waybillSelect" class="form-select">
                    <option value="">请选择您的运单</option>
                </select>
            </div>

            <div class="form-group">
                <label class="form-label">评分</label>
                <div class="star-rating">
                    <input type="radio" name="rating" value="5" id="star5" />
                    <label for="star5" title="5 星"><i class="fas fa-star"></i></label>
                    <input type="radio" name="rating" value="4" id="star4" />
                    <label for="star4" title="4 星"><i class="fas fa-star"></i></label>
                    <input type="radio" name="rating" value="3" id="star3" />
                    <label for="star3" title="3 星"><i class="fas fa-star"></i></label>
                    <input type="radio" name="rating" value="2" id="star2" />
                    <label for="star2" title="2 星"><i class="fas fa-star"></i></label>
                    <input type="radio" name="rating" value="1" id="star1" />
                    <label for="star1" title="1 星"><i class="fas fa-star"></i></label>
                </div>
            </div>

            <div class="form-group">
                <label class="form-label">评价内容</label>
                <textarea id="commentContent" class="form-textarea" rows="5" placeholder="请输入您的评价内容..."></textarea>
            </div>

            <div class="form-actions">
                <button class="btn-cancel" onclick="closeAddCommentModal()">取消</button>
                <button class="btn-submit" onclick="submitComment()">提交评价</button>
            </div>
        </div>
    </div>
</div>

<!-- ✅ 新增Toast提示容器 -->
<div class="toast" id="toast">
    <i class="fas fa-check-circle"></i>
    <span id="toastText"></span>
</div>

<script>
    let myWaybills = [];
    let currentFilters = {
        rating: null,
        keyword: '',
        onlyMy: false
    };

    // ✅ 新增Toast显示方法
    function showToast(message) {
        const toast = document.getElementById('toast');
        const toastText = document.getElementById('toastText');
        toastText.textContent = message;
        toast.classList.add('show');
        setTimeout(() => {
            toast.classList.remove('show');
        }, 3000);
    }

    // 页面加载时获取用户的运单
    $(document).ready(function() {
        console.log('页面加载完成，开始获取运单...');
        loadMyWaybills();

        // 从 URL 参数中恢复筛选状态
        const urlParams = new URLSearchParams(window.location.search);
        currentFilters.rating = urlParams.get('rating');
        currentFilters.keyword = urlParams.get('keyword') || '';
        currentFilters.onlyMy = urlParams.get('onlyMy') === 'true';

        // 根据是否有搜索条件显示清除按钮
        updateClearButton();
    });

    // 更新清除按钮显示状态
    function updateClearButton() {
        const keyword = document.getElementById('searchInput').value.trim();
        const onlyMy = document.getElementById('onlyMyCheckbox').checked;
        const clearBtn = document.getElementById('clearSearchBtn');

        if (keyword.length > 0 || onlyMy) {
            clearBtn.style.display = 'flex';
        } else {
            clearBtn.style.display = 'none';
        }
    }

    // 搜索评论
    function searchComments() {
        const keyword = document.getElementById('searchInput').value.trim();
        const onlyMy = document.getElementById('onlyMyCheckbox').checked;
        const rating = currentFilters.rating;

        updateFilters(keyword, onlyMy, rating);
    }

    // 清除搜索
    function clearSearch() {
        document.getElementById('searchInput').value = '';
        document.getElementById('onlyMyCheckbox').checked = false;

        let url = '${pageContext.request.contextPath}/user/toComments';
        const params = [];

        const rating = currentFilters.rating;
        if (rating !== null && rating !== undefined && rating !== '') {
            params.push('rating=' + rating);
        }

        if (params.length > 0) {
            url += '?' + params.join('&');
        }
        window.location.href = url;
    }
    // 切换只看我的
    function toggleMyComments() {
        const onlyMy = document.getElementById('onlyMyCheckbox').checked;
        const keyword = document.getElementById('searchInput').value.trim();
        const rating = currentFilters.rating;

        updateFilters(keyword, onlyMy, rating);
    }

    // 更新筛选条件并重新加载
    function updateFilters(keyword, onlyMy, rating) {
        let url = '${pageContext.request.contextPath}/user/toComments';
        const params = [];

        if (rating !== null && rating !== undefined && rating !== '') {
            params.push('rating=' + rating);
        }
        if (keyword && keyword.length > 0) {
            params.push('keyword=' + encodeURIComponent(keyword));
        }
        if (onlyMy) {
            params.push('onlyMy=true');
        }

        if (params.length > 0) {
            url += '?' + params.join('&');
        }
        window.location.href = url;
    }

    // 加载用户的运单
    function loadMyWaybills() {
        console.log('请求 URL:', '${pageContext.request.contextPath}/user/getMyWaybills');
        $.ajax({
            url: '${pageContext.request.contextPath}/user/getMyWaybills',
            type: 'GET',
            dataType: 'json',
            success: function(res) {
                console.log('=== 运单数据响应 ===');
                console.log('完整响应:', res);
                console.log('success:', res.success);
                console.log('waybills:', res.waybills);
                if (res.waybills) {
                    console.log('运单数量:', res.waybills.length);
                    res.waybills.forEach(function(w, i) {
                        console.log('运单' + i + ':', w);
                    });
                }

                if (res.success && res.waybills && res.waybills.length > 0) {
                    myWaybills = res.waybills;
                    populateWaybillSelect(res.waybills);
                    console.log('运单加载成功，共' + res.waybills.length + '条');
                } else if (res.success && (!res.waybills || res.waybills.length === 0)) {
                    $('#waybillSelect').html('<option value="">暂无运单</option>');
                    console.log('暂无运单数据');
                } else {
                    console.error('获取运单失败:', res.msg);
                    alert(res.msg || '获取运单失败');
                }
            },
            error: function(xhr, status, error) {
                console.error('=== AJAX 错误 ===');
                console.error('状态:', status);
                console.error('错误:', error);
                console.error('响应状态码:', xhr.status);
                console.error('响应内容:', xhr.responseText);
                alert('获取运单失败，请刷新页面重试');
            }
        });
    }

    // 填充运单下拉框
    function populateWaybillSelect(waybills) {
        const $select = $('#waybillSelect');
        console.log('开始填充下拉框，jQuery 对象:', $select);
        console.log('原始 HTML:', $select.html());
        console.log('完整运单数据:', JSON.stringify(waybills, null, 2));

        // 清空并添加默认选项
        $select.empty().append('<option value="">请选择您的运单</option>');

        waybills.forEach(function(waybill) {
            console.log('处理运单对象:', waybill);
            console.log('waybill 的所有键:', Object.keys(waybill));

            // 尝试不同的字段名
            const id = waybill.id || waybill.waybillId || waybill.ID || waybill['id'];
            const code = waybill.waybillCode || waybill.waybill_code || waybill.code || '';
            const goods = waybill.goodsName || waybill.goods_name || waybill.goods || '';

            // 检查是否已评价：通过 remark 字段判断
            const hasComment = waybill.remark === '已评价';

            console.log('提取的 ID:', id);
            console.log('提取的编号:', code);
            console.log('提取的货物名:', goods);
            console.log('是否已评价 (通过 remark 判断):', hasComment);
            console.log('remark 字段值:', waybill.remark);

            // 使用字符串拼接而不是模板字符串
            const displayText = code + ' - ' + goods;
            let optionHtml = '';
            if (hasComment) {
                optionHtml = '<option value="' + id + '" disabled>✓ ' + displayText + ' (已评价)</option>';
            } else {
                optionHtml = '<option value="' + id + '">' + displayText + '</option>';
            }
            console.log('生成的 HTML:', optionHtml);
            $select.append(optionHtml);
        });

        console.log('填充后的 HTML:', $select.html());
    }

    // 显示发布评价模态框
    function showAddCommentModal() {
        if (myWaybills.length === 0) {
            alert('您还没有运单，无法发布评价');
            return;
        }
        document.getElementById('addCommentModal').classList.add('active');
        document.body.style.overflow = 'hidden';
    }

    // 关闭发布评价模态框
    function closeAddCommentModal() {
        document.getElementById('addCommentModal').classList.remove('active');
        document.body.style.overflow = '';
        // 清空表单
        document.getElementById('waybillSelect').value = '';
        document.getElementById('commentContent').value = '';
        const radios = document.querySelectorAll('input[name="rating"]');
        radios.forEach(radio => radio.checked = false);
    }

    // 提交评价
    function submitComment() {
        const waybillId = document.getElementById('waybillSelect').value;
        const rating = document.querySelector('input[name="rating"]:checked');
        const content = document.getElementById('commentContent').value.trim();

        if (!waybillId) {
            alert('请选择运单');
            return;
        }

        if (!rating) {
            alert('请选择评分');
            return;
        }

        if (!content) {
            alert('请输入评价内容');
            return;
        }

        $.ajax({
            url: '${pageContext.request.contextPath}/user/addComment',
            type: 'POST',
            data: {
                waybillId: waybillId,
                rating: rating.value,
                content: content
            },
            success: function(res) {
                if (res.success) {
                    // ✅ 替换alert为Toast
                    showToast('评价成功');
                    closeAddCommentModal();
                    setTimeout(() => {
                        location.reload();
                    }, 1500);
                } else {
                    alert(res.msg || '评价失败，请重试');
                }
            },
            error: function() {
                alert('网络错误，请重试');
            }
        });
    }

    // 切换回复框
    function toggleReply(commentId) {
        const replyArea = document.getElementById('replyArea' + commentId);
        if (replyArea.classList.contains('active')) {
            replyArea.classList.remove('active');
        } else {
            replyArea.classList.add('active');
        }
    }

    // 提交回复
    function submitReply(commentId) {
        const replyText = document.getElementById('replyText' + commentId).value.trim();
        if (!replyText) {
            alert('请输入回复内容');
            return;
        }

        fetch('${pageContext.request.contextPath}/user/replyComment', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/x-www-form-urlencoded',
            },
            body: 'commentId=' + commentId + '&replyContent=' + encodeURIComponent(replyText)
        })
            .then(response => response.json())
            .then(res => {
                if (res.success) {
                    // ✅ 替换alert为Toast
                    showToast('回复成功');
                    setTimeout(() => {
                        location.reload();
                    }, 1500);
                } else {
                    alert(res.msg || '回复失败，请重试');
                }
            })
            .catch(error => {
                console.error('Error:', error);
                alert('网络错误，请重试');
            });
    }

    // 点击遮罩层关闭模态框
    document.getElementById('addCommentModal').addEventListener('click', function(e) {
        if (e.target === this) {
            closeAddCommentModal();
        }
    });
</script>

</body>
</html>