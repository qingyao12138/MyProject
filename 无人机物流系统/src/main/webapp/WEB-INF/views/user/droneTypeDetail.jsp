<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>无人机类型详解 - 无人机货物运送系统</title>
    <style>
        * {
            margin: 0;
            padding: 0;
            box-sizing: border-box;
            font-family: "Microsoft YaHei", sans-serif;
        }
        body {
            background-color: #f8fafc;
            min-height: 100vh;
        }

        /* 顶部导航栏 */
        .header {
            background-color: #00b4c8;
            color: white;
            padding: 18px 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            box-shadow: 0 2px 8px rgba(0, 180, 200, 0.2);
        }
        .header .title {
            font-size: 20px;
            font-weight: bold;
        }
        .header .user-info {
            display: flex;
            align-items: center;
            gap: 20px;
            font-size: 16px;
        }
        .header .back-link {
            color: white;
            text-decoration: none;
            transition: opacity 0.3s;
        }
        .header .back-link:hover {
            opacity: 0.8;
        }

        /* 主容器 */
        .container {
            width: 92%;
            max-width: 1400px;
            margin: 30px auto;
        }

        /* 页面标题 */
        .page-title {
            font-size: 28px;
            font-weight: bold;
            color: #333;
            margin-bottom: 30px;
            display: flex;
            align-items: center;
            gap: 12px;
        }
        .page-title i {
            color: #00b4c8;
        }

        /* 无人机类型卡片网格 */
        .drone-types-container {
            display: grid;
            grid-template-columns: repeat(2, 1fr);
            gap: 30px;
            margin-bottom: 40px;
        }

        /* 单个无人机类型卡片 */
        .drone-detail-card {
            background: white;
            border-radius: 16px;
            overflow: hidden;
            box-shadow: 0 6px 20px rgba(0, 0, 0, 0.08);
            transition: all 0.3s;
        }
        .drone-detail-card:hover {
            transform: translateY(-5px);
            box-shadow: 0 12px 35px rgba(0, 180, 200, 0.2);
        }

        /* 卡片头部 */
        .card-header {
            background: linear-gradient(135deg, #00b4c8 0%, #26c6da 100%);
            color: white;
            padding: 25px;
            text-align: center;
        }
        .card-header .icon {
            font-size: 56px;
            margin-bottom: 10px;
        }
        .card-header .name {
            font-size: 22px;
            font-weight: bold;
        }

        /* 卡片主体 */
        .card-body {
            padding: 25px;
        }

        /* 参数表格 */
        .specs-table {
            width: 100%;
            border-collapse: collapse;
        }
        .specs-table tr {
            border-bottom: 1px solid #f0f0f0;
        }
        .specs-table tr:last-child {
            border-bottom: none;
        }
        .specs-table td {
            padding: 12px 0;
        }
        .specs-table .label {
            font-weight: 600;
            color: #666;
            width: 40%;
        }
        .specs-table .value {
            color: #333;
            font-weight: 500;
        }

        /* 特点列表 */
        .features-list {
            margin-top: 20px;
            padding: 20px;
            background: #f8fafc;
            border-radius: 8px;
        }
        .features-list h4 {
            font-size: 16px;
            color: #333;
            margin-bottom: 12px;
        }
        .features-list ul {
            list-style: none;
        }
        .features-list li {
            padding: 8px 0;
            color: #666;
            font-size: 14px;
            display: flex;
            align-items: flex-start;
            gap: 8px;
        }
        .features-list li::before {
            content: '✓';
            color: #00b4c8;
            font-weight: bold;
        }

        /* 应用场景 */
        .usage-scenario {
            margin-top: 15px;
            padding: 15px;
            background: linear-gradient(135deg, #e0f7fa 0%, #f0fbfc 100%);
            border-left: 4px solid #00b4c8;
            border-radius: 8px;
        }
        .usage-scenario h4 {
            font-size: 15px;
            color: #00838f;
            margin-bottom: 8px;
        }
        .usage-scenario p {
            font-size: 14px;
            color: #555;
            line-height: 1.6;
        }

        /* 底部操作栏 */
        .action-bar {
            text-align: center;
            margin-top: 30px;
        }
        .btn-back {
            display: inline-block;
            padding: 12px 35px;
            background: linear-gradient(135deg, #00b4c8 0%, #26c6da 100%);
            color: white;
            text-decoration: none;
            border-radius: 8px;
            font-size: 16px;
            font-weight: 500;
            transition: all 0.3s;
            box-shadow: 0 4px 15px rgba(0, 180, 200, 0.2);
        }
        .btn-back:hover {
            transform: translateY(-2px);
            box-shadow: 0 6px 20px rgba(0, 180, 200, 0.3);
        }

        /* 响应式布局 */
        @media (max-width: 768px) {
            .drone-types-container {
                grid-template-columns: 1fr;
            }
        }
    </style>
</head>
<body>
<!-- 顶部导航栏 -->
<div class="header">
    <div class="title">无人机类型详解</div>
    <div class="user-info">
        <span>欢迎您，${loginUser.username}</span>
        <a href="${pageContext.request.contextPath}/user/index" class="back-link">⮂ 返回首页</a>
    </div>
</div>

<!-- 主容器 -->
<div class="container">
    <!-- 页面标题 -->
    <div class="page-title">
        <i>🚁</i> 四种无人机类型详细介绍
    </div>

    <!-- 无人机类型卡片 -->
    <div class="drone-types-container">
        <!-- 超近程轻型 -->
        <div class="drone-detail-card">
            <div class="card-header">
                <div class="icon">🕊️</div>
                <div class="name">超近程轻型无人机</div>
            </div>
            <div class="card-body">
                <table class="specs-table">
                    <tr>
                        <td class="label">载重范围</td>
                        <td class="value">1-5 kg</td>
                    </tr>
                    <tr>
                        <td class="label">飞行距离</td>
                        <td class="value">0-10 km</td>
                    </tr>
                    <tr>
                        <td class="label">续航时间</td>
                        <td class="value">15-25 分钟</td>
                    </tr>
                    <tr>
                        <td class="label">飞行速度</td>
                        <td class="value">40-60 km/h</td>
                    </tr>
                    <tr>
                        <td class="label">避障等级</td>
                        <td class="value">视觉 + 基础激光</td>
                    </tr>
                </table>

                <div class="features-list">
                    <h4>核心特点</h4>
                    <ul>
                        <li>轻巧灵活，适合城市短途配送</li>
                        <li>起降要求低，可在狭小空间操作</li>
                        <li>运营成本低，经济实惠</li>
                        <li>快速响应，即时配送</li>
                    </ul>
                </div>

                <div class="usage-scenario">
                    <h4>适用场景</h4>
                    <p>文件快递、小型包裹、餐饮外卖、紧急药品等轻量物品的同城极速配送。</p>
                </div>
            </div>
        </div>

        <!-- 中近程标准 -->
        <div class="drone-detail-card">
            <div class="card-header">
                <div class="icon">✈️</div>
                <div class="name">中近程标准无人机</div>
            </div>
            <div class="card-body">
                <table class="specs-table">
                    <tr>
                        <td class="label">载重范围</td>
                        <td class="value">5-30 kg</td>
                    </tr>
                    <tr>
                        <td class="label">飞行距离</td>
                        <td class="value">10-20 km</td>
                    </tr>
                    <tr>
                        <td class="label">续航时间</td>
                        <td class="value">25-40 分钟</td>
                    </tr>
                    <tr>
                        <td class="label">飞行速度</td>
                        <td class="value">60-80 km/h</td>
                    </tr>
                    <tr>
                        <td class="label">避障等级</td>
                        <td class="value">三传感融合全向避障</td>
                    </tr>
                </table>

                <div class="features-list">
                    <h4>核心特点</h4>
                    <ul>
                        <li>均衡性能，适用性广泛</li>
                        <li>智能避障系统，安全可靠</li>
                        <li>中等载重，满足大部分需求</li>
                        <li>自动化程度高，操作简便</li>
                    </ul>
                </div>

                <div class="usage-scenario">
                    <h4>适用场景</h4>
                    <p>电子产品、服装百货、生鲜食品、图书文具等标准货物的城郊配送。</p>
                </div>
            </div>
        </div>

        <!-- 远程重载 -->
        <div class="drone-detail-card">
            <div class="card-header">
                <div class="icon">🚀</div>
                <div class="name">远程重载无人机</div>
            </div>
            <div class="card-body">
                <table class="specs-table">
                    <tr>
                        <td class="label">载重范围</td>
                        <td class="value">30-80 kg</td>
                    </tr>
                    <tr>
                        <td class="label">飞行距离</td>
                        <td class="value">20-40 km</td>
                    </tr>
                    <tr>
                        <td class="label">续航时间</td>
                        <td class="value">40-60 分钟</td>
                    </tr>
                    <tr>
                        <td class="label">飞行速度</td>
                        <td class="value">70-90 km/h</td>
                    </tr>
                    <tr>
                        <td class="label">避障等级</td>
                        <td class="value">双雷达 + 远距离识别</td>
                    </tr>
                </table>

                <div class="features-list">
                    <h4>核心特点</h4>
                    <ul>
                        <li>强大载重能力，应对重型货物</li>
                        <li>长续航，跨区域配送</li>
                        <li>高速飞行，效率优先</li>
                        <li>先进雷达系统，全天候作业</li>
                    </ul>
                </div>

                <div class="usage-scenario">
                    <h4>适用场景</h4>
                    <p>大型设备配件、批量物资、重型机械零件、大宗商品的长途运输。</p>
                </div>
            </div>
        </div>

        <!-- 超远程应急 -->
        <div class="drone-detail-card">
            <div class="card-header">
                <div class="icon">🛡️</div>
                <div class="name">超远程应急无人机</div>
            </div>
            <div class="card-body">
                <table class="specs-table">
                    <tr>
                        <td class="label">载重范围</td>
                        <td class="value">80-100 kg</td>
                    </tr>
                    <tr>
                        <td class="label">飞行距离</td>
                        <td class="value">5-15 km</td>
                    </tr>
                    <tr>
                        <td class="label">续航时间</td>
                        <td class="value">20-35 分钟</td>
                    </tr>
                    <tr>
                        <td class="label">飞行速度</td>
                        <td class="value">50-70 km/h</td>
                    </tr>
                    <tr>
                        <td class="label">避障等级</td>
                        <td class="value">冗余避障 + 降落伞+ADS-B</td>
                    </tr>
                </table>

                <div class="features-list">
                    <h4>核心特点</h4>
                    <ul>
                        <li>超强载重能力，极限运输</li>
                        <li>多重安全冗余系统</li>
                        <li>配备 ADS-B 航空监视</li>
                        <li>应急情况下的高可靠性</li>
                    </ul>
                </div>

                <div class="usage-scenario">
                    <h4>适用场景</h4>
                    <p>应急救援物资、医疗急救设备、大型仪器、特殊装备等关键物资的紧急投送。</p>
                </div>
            </div>
        </div>
    </div>

    <!-- 底部操作栏 -->
    <div class="action-bar">
        <a href="${pageContext.request.contextPath}/user/index" class="btn-back">🏠 返回用户首页</a>
    </div>
</div>
</body>
</html>
