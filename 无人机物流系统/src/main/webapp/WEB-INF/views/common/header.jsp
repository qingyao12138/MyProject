<%-- 顶部导航栏通用组件 --%>
<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!-- 顶部导航栏样式 -->
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
<style>
    /* 顶部导航 - 蓝色渐变 */
    .header {
        background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
        color: white;
        padding: 0 40px;
        height: 68px;
        display: flex;
        align-items: center;
        justify-content: space-between;
        border-bottom: 1px solid rgba(255, 255, 255, 0.2);
        position: sticky;
        top: 0;
        z-index: 50;
        box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
    }

    .header .logo {
        display: flex;
        align-items: center;
        gap: 12px;
        font-size: 18px;
        font-weight: 600;
    }

    .header .logo i {
        font-size: 24px;
    }

    .header .nav-links {
        display: flex;
        align-items: center;
        gap: 20px;
    }

    .header .nav-links a {
        color: white;
        text-decoration: none;
        padding: 8px 16px;
        border-radius: 30px;
        transition: all 0.2s;
        font-size: 14px;
        background: rgba(255, 255, 255, 0.15);
        display: flex;
        align-items: center;
        gap: 6px;
    }

    .header .nav-links a:hover {
        background: rgba(255, 255, 255, 0.25);
        transform: translateY(-2px);
    }

    .header .nav-links a.active {
        background: rgba(255, 255, 255, 0.3);
        font-weight: 600;
    }

    .header .logout a {
        color: white;
        text-decoration: none;
        padding: 8px 16px;
        border-radius: 30px;
        transition: all 0.2s;
        font-size: 14px;
        background: rgba(255, 255, 255, 0.2);
        display: flex;
        align-items: center;
        gap: 6px;
    }

    .header .logout a:hover {
        background: rgba(255, 255, 255, 0.3);
    }

    /* 移动端菜单按钮 */
    .mobile-menu-btn {
        display: none;
        background: rgba(255, 255, 255, 0.2);
        border: none;
        color: white;
        font-size: 20px;
        padding: 8px 12px;
        border-radius: 8px;
        cursor: pointer;
        transition: all 0.2s;
    }

    .mobile-menu-btn:hover {
        background: rgba(255, 255, 255, 0.3);
    }

    @media (max-width: 768px) {
        .header {
            padding: 0 20px;
        }

        .header .nav-links {
            display: none;
        }

        .mobile-menu-btn {
            display: block;
        }
    }
</style>

<!-- 顶部导航栏 HTML -->
<c:choose>
    <c:when test="${sessionScope.adminUser != null}">
        <!-- 管理员导航栏 -->
        <header class="header">
            <div class="logo">
                <i class="fas fa-drone"></i>
                <span>无人机配送系统 - 管理端</span>
            </div>
            <nav class="nav-links">
                <a href="${pageContext.request.contextPath}/admin/index" class="${pageContext.request.servletPath == '/admin/index' ? 'active' : ''}">
                    <i class="fas fa-home"></i> 首页
                </a>
                <a href="${pageContext.request.contextPath}/admin/users" class="${pageContext.request.servletPath == '/admin/users' ? 'active' : ''}">
                    <i class="fas fa-users"></i> 用户管理
                </a>
                <a href="${pageContext.request.contextPath}/admin/waybills" class="${pageContext.request.servletPath == '/admin/waybills' ? 'active' : ''}">
                    <i class="fas fa-shipping-fast"></i> 运单管理
                </a>
                <a href="${pageContext.request.contextPath}/admin/drones" class="${pageContext.request.servletPath == '/admin/drones' ? 'active' : ''}">
                    <i class="fas fa-plane"></i> 无人机管理
                </a>
                <a href="${pageContext.request.contextPath}/admin/weathers" class="${pageContext.request.servletPath == '/admin/weathers' ? 'active' : ''}">
                    <i class="fas fa-cloud-sun"></i> 天气监控
                </a>
            </nav>
            <div class="logout">
                <a href="${pageContext.request.contextPath}/logout">
                    <i class="fas fa-sign-out-alt"></i> 退出登录
                </a>
            </div>
            <button class="mobile-menu-btn" onclick="toggleMobileMenu()">
                <i class="fas fa-bars"></i>
            </button>
        </header>
    </c:when>
    <c:when test="${sessionScope.user != null}">
        <!-- 普通用户导航栏 -->
        <header class="header">
            <div class="logo">
                <i class="fas fa-drone"></i>
                <span>无人机配送系统</span>
            </div>
            <nav class="nav-links">
                <a href="${pageContext.request.contextPath}/user/index" class="${pageContext.request.servletPath == '/user/index' ? 'active' : ''}">
                    <i class="fas fa-home"></i> 首页
                </a>
                <a href="${pageContext.request.contextPath}/user/submitWaybill" class="${pageContext.request.servletPath == '/user/submitWaybill' ? 'active' : ''}">
                    <i class="fas fa-plus-circle"></i> 提交运单
                </a>
                <a href="${pageContext.request.contextPath}/user/myWaybills" class="${pageContext.request.servletPath == '/user/myWaybills' ? 'active' : ''}">
                    <i class="fas fa-list"></i> 我的运单
                </a>
                <a href="${pageContext.request.contextPath}/user/editInfo" class="${pageContext.request.servletPath == '/user/editInfo' ? 'active' : ''}">
                    <i class="fas fa-user-edit"></i> 个人信息
                </a>
            </nav>
            <div class="logout">
                <a href="${pageContext.request.contextPath}/logout">
                    <i class="fas fa-sign-out-alt"></i> 退出登录
                </a>
            </div>
            <button class="mobile-menu-btn" onclick="toggleMobileMenu()">
                <i class="fas fa-bars"></i>
            </button>
        </header>
    </c:when>
</c:choose>

<script>
    function toggleMobileMenu() {
        var navLinks = document.querySelector('.nav-links');
        if (navLinks.style.display === 'block') {
            navLinks.style.display = 'none';
        } else {
            navLinks.style.display = 'block';
            navLinks.style.position = 'absolute';
            navLinks.style.top = '68px';
            navLinks.style.right = '20px';
            navLinks.style.background = 'rgba(59, 130, 246, 0.95)';
            navLinks.style.padding = '20px';
            navLinks.style.borderRadius = '12px';
            navLinks.style.boxShadow = '0 4px 12px rgba(0,0,0,0.15)';
            navLinks.style.flexDirection = 'column';
            navLinks.style.gap = '10px';
            navLinks.style.minWidth = '200px';
        }
    }
</script>
