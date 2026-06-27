<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>管理员首页 - 无人机货物运送系统</title>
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
            align-items: start;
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
            text-align: center;
            position: sticky;
            top: 100px;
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
            .header {
                padding: 0 24px;
                height: 64px;
            }
        }

        @media (max-width: 600px) {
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
        
        /* 地图容器样式 */
        .map-section {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 24px;
            border: 1px solid rgba(233, 233, 239, 0.6);
            margin-bottom: 32px;
        }
        
        .map-header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 16px;
        }
        
        .map-title {
            font-size: 20px;
            font-weight: 600;
            color: #1d1d1f;
        }
        
        .map-stats {
            font-size: 16px;
            font-weight: 600;
            color: #1d1d1f;
            z-index: 10;
            position: relative;
            background: rgba(59, 130, 246, 0.1);
            padding: 6px 14px;
            border-radius: 8px;
            border: 1px solid rgba(59, 130, 246, 0.2);
        }
        
        #droneMap {
            width: 100%;
            height: 500px;
            border-radius: 16px;
            overflow: hidden;
        }
    </style>
    
    <!-- 引入高德地图公共库 -->
    <script src="${pageContext.request.contextPath}/js/amap-common.js"></script>
    
    <script type="text/javascript">
        window._AMapSecurityConfig = {
            securityJsCode: '${amap_security_code}'
        };
    </script>
    <script src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}&callback=initMap"></script>
</head>
<body>

<!-- 顶部导航 - 淡蓝色渐变 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <div class="user-area">
        <span class="username">系统管理员</span>
        <a href="${pageContext.request.contextPath}/logout" class="logout">退出登录</a>
    </div>
</div>

<div class="container">
    <!-- 左侧栏 -->
    <div>
        <!-- 管理员信息卡片 -->
        <div class="sidebar-card">
            <div class="avatar">
                <i class="fas fa-user-shield"></i>
            </div>
            <div class="username-large">系统管理员</div>
            <div class="role-badge">最高权限账户 | 管理系统所有功能</div>
        </div>
    </div>

    <!-- 右侧内容区 -->
    <div>
        <!-- 无人机实时位置地图 -->
        <div class="map-section">
            <div class="map-header">
                <div class="map-title">
                    <i class="fas fa-map-marked-alt" style="color: #3b82f6; margin-right: 8px;"></i>
                    无人机实时监控
                </div>
                <div class="map-stats">
                    <button id="toggleLabelsBtn" onclick="toggleLabels()" style="padding: 6px 12px; border: none; border-radius: 6px; background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; cursor: pointer; font-size: 12px; margin-right: 12px; transition: all 0.3s;">
                        <i class="fa fa-eye-slash"></i> 隐藏信息框
                    </button>
                    <span id="mapStats">加载中...</span>
                </div>
            </div>
            <div id="droneMap"></div>
        </div>
        
        <!-- 功能卡片 - 所有链接完全保留 -->
        <div class="card-grid">
            <div class="card">
                <div class="icon"><i class="fas fa-user-plus"></i></div>
                <div class="card-title">添加管理员</div>
                <div class="card-desc">创建新的管理员账户</div>
                <a href="${pageContext.request.contextPath}/admin/toAddAdmin" class="btn">立即添加</a>
            </div>

            <div class="card">
                <div class="icon"><i class="fas fa-users"></i></div>
                <div class="card-title">用户管理</div>
                <div class="card-desc">管理系统注册用户</div>
                <a href="${pageContext.request.contextPath}/admin/allUsers" class="btn">进入管理</a>
            </div>

            <div class="card">
                <div class="icon"><i class="fas fa-file-text"></i></div>
                <div class="card-title">运单管理</div>
                <div class="card-desc">审核、管理运单信息</div>
                <a href="${pageContext.request.contextPath}/admin/allWaybills" class="btn">查看运单</a>
            </div>

            <div class="card">
                <div class="icon"><i class="fas fa-plane"></i></div>
                <div class="card-title">无人机管理</div>
                <div class="card-desc">监控无人机运行状态</div>
                <a href="${pageContext.request.contextPath}/admin/allDrones" class="btn">状态监控</a>
            </div>

            <div class="card">
                <div class="icon"><i class="fas fa-cloud"></i></div>
                <div class="card-title">天气详情</div>
                <div class="card-desc">查看实时天气数据</div>
                <a href="${pageContext.request.contextPath}/admin/allWeathers" class="btn">查看天气</a>
            </div>

            <div class="card">
                <div class="icon"><i class="fas fa-microphone"></i></div>
                <div class="card-title">AI 语音控制</div>
                <div class="card-desc">语音控制无人机</div>
                <a href="${pageContext.request.contextPath}/admin/voiceControl" class="btn">开始使用</a>
            </div>
        </div>
    </div>
</div>

<script>
    let map;
    let markers = {};
    let isMapInitialized = false;  // 防止重复初始化
    let labelsVisible = true;  // 控制信息框显示/隐藏，默认为 true（显示）
    const contextPath = '${pageContext.request.contextPath}';
    
    // 切换信息框显示/隐藏
    function toggleLabels() {
        labelsVisible = !labelsVisible;
        const btn = document.getElementById('toggleLabelsBtn');
        
        console.log('🔄 切换信息框，当前状态:', labelsVisible ? '显示' : '隐藏');
        console.log('📊 当前标记数量:', Object.keys(markers).length);
        
        // 先切换状态，再更新所有标记
        Object.values(markers).forEach((marker, index) => {
            console.log('处理标记 ' + (index + 1) + '/' + Object.keys(markers).length);
            if (labelsVisible) {
                // 显示信息框
                const droneData = marker.getExtData();
                console.log('📦 获取无人机数据:', droneData);
                if (droneData) {
                    marker.setLabel({
                        content: createLabelContent(droneData),
                        direction: 'top'
                    });
                    console.log('✅ 信息框已显示');
                }
            } else {
                // 隐藏信息框
                marker.setLabel({
                    content: '',
                    direction: 'top'
                });
                console.log('✅ 信息框已隐藏');
            }
        });
        
        // 更新按钮文本和样式
        updateButtonText();
        
        console.log('📦 信息框最终状态:', labelsVisible ? '已显示' : '已隐藏');
    }
    
    // 更新按钮文本
    function updateButtonText() {
        const btn = document.getElementById('toggleLabelsBtn');
        if (!btn) return;  // 安全检查
        if (labelsVisible) {
            btn.innerHTML = '<i class="fa fa-eye-slash"></i> 隐藏信息框';
            btn.style.background = 'linear-gradient(135deg, #667eea 0%, #764ba2 100%)';
        } else {
            btn.innerHTML = '<i class="fa fa-eye"></i> 显示信息框';
            btn.style.background = 'linear-gradient(135deg, #a0a0a0 0%, #808080 100%)';
        }
    }
    
    // 初始化地图
    function initMap() {
        // 防止重复初始化
        if (isMapInitialized) {
            console.log('⚠️ 地图已初始化，跳过');
            return;
        }
        
        // 使用公共库初始化地图
        map = initCommonMap('droneMap', {
            zoom: 13,
            center: [108.7051, 34.3416]
        });
        
        isMapInitialized = true;
        console.log('✅ 地图初始化完成');
        
        // 首次加载无人机位置
        loadDronePositions();
        
        // 每 10 秒刷新一次
        setInterval(loadDronePositions, 10000);
    }
    
    // 加载所有无人机位置
    function loadDronePositions() {
        fetch(contextPath + '/admin/api/allDronePositions')
            .then(response => response.json())
            .then(data => {
                if (data.success && data.data) {
                    updateDroneMarkers(data.data);
                    updateStats(data.data.length);
                } else {
                    console.error('获取无人机位置失败:', data.message);
                }
            })
            .catch(error => {
                console.error('请求出错:', error);
            });
    }
    
    // 更新无人机标记
    function updateDroneMarkers(drones) {
        console.log('📍 收到无人机数据:', drones);
        console.log('🗺️ 地图对象:', map);
        
        drones.forEach(drone => {
            const droneId = drone.id;
            const lng = drone.longitude;
            const lat = drone.latitude;
            
            console.log('🚁 无人机 ' + drone.droneCode + ':', drone);
            
            if (!lng || !lat) {
                console.log('⚠️ 无人机 ' + drone.droneCode + ' 没有位置数据');
                return; // 跳过没有位置的无人机
            }
            
            console.log('✅ 无人机 ' + drone.droneCode + ' 有位置数据:', lng, lat);
            
            // 如果标记已存在，更新位置
            if (markers[droneId]) {
                console.log('🔄 更新已存在的标记: ' + drone.droneCode);
                markers[droneId].setPosition([lng, lat]);
                // 根据 labelsVisible 状态决定是显示还是隐藏信息框
                if (labelsVisible) {
                    markers[droneId].setLabel({
                        content: createLabelContent(drone),
                        direction: 'top'
                    });
                } else {
                    // 主动清除标签，确保信息框隐藏
                    markers[droneId].setLabel(null);
                }
            } else {
                // 创建新标记
                console.log('🆕 创建新标记: ' + drone.droneCode);
                try {
                    const marker = createDroneMarker(drone, lng, lat);
                    console.log('✅ 标记创建成功:', marker);
                    markers[droneId] = marker;
                    map.add(marker);
                    // createDroneMarker 已经根据 labelsVisible 设置了标签，无需重复设置
                    console.log('✅ 标记已添加到地图: ' + drone.droneCode);
                } catch (error) {
                    console.error('❌ 创建标记失败: ' + drone.droneCode, error);
                }
            }
        });
        
        console.log('📊 当前标记数量:', Object.keys(markers).length);
        
        // 如果有无人机，调整地图视野
        if (drones.length > 0) {
            const validDrones = drones.filter(d => d.longitude && d.latitude);
            if (validDrones.length > 0) {
                const bounds = new AMap.Bounds(
                    [validDrones[0].longitude, validDrones[0].latitude],
                    [validDrones[0].longitude, validDrones[0].latitude]
                );
                map.setFitView();
                console.log('✅ 地图视野已调整');
            }
        }
    }
    
    // 创建绿色定位标点（带白色边框和定位图标）
    function createGreenMarkerContent() {
        return '<div style="' +
            'background: #07c160;' +
            'border: 3px solid white;' +
            'border-radius: 50%;' +
            'width: 32px;' +
            'height: 32px;' +
            'box-shadow: 0 2px 8px rgba(0,0,0,0.3);' +
            'display: flex;' +
            'align-items: center;' +
            'justify-content: center;' +
            '"><i class="fa fa-map-marker" style="color: white; font-size: 18px;"></i></div>';
    }
    
    // 创建标签内容（支持逆地理编码）
    function createLabelContent(drone) {
        const statusText = getStatusText(drone.status);
        let address = drone.address;
        
        // 如果地址为空，使用逆地理编码获取地址
        if (!address || address === '未知位置') {
            const lng = drone.longitude;
            const lat = drone.latitude;
            if (lng && lat) {
                // 异步获取地址
                getAddressByCoordinates(lng, lat, drone.id);
                address = '加载中...';
            } else {
                address = '未知位置';
            }
        }
        
        return '<div style="background: white; padding: 8px 12px; border-radius: 8px; box-shadow: 0 2px 8px rgba(0,0,0,0.15); font-size: 12px; min-width: 120px;">' +
            '<div style="font-weight: 600; margin-bottom: 4px; color: #1d1d1f;">🚁 ' + drone.droneCode + '</div>' +
            '<div style="color: #666; margin-bottom: 2px;">状态: ' + statusText + '</div>' +
            '<div style="color: #999; font-size: 11px;">📍 ' + address + '</div>' +
            '</div>';
    }
    
    // 通过经纬度获取地址（逆地理编码）
    function getAddressByCoordinates(lng, lat, droneId) {
        // 先加载 Geocoder 插件
        AMap.plugin('AMap.Geocoder', function() {
            const geocoder = new AMap.Geocoder({ city: '' });
            geocoder.getAddress([lng, lat], function(status, result) {
                if (status === 'complete' && result.regeocode) {
                    const address = result.regeocode.formattedAddress;
                    // 更新标签内容
                    const marker = markers[droneId];
                    if (marker) {
                        const droneData = marker.getExtData();
                        if (droneData) {
                            droneData.address = address;  // 更新地址
                            // 只有在信息框显示状态下才更新标签
                            if (labelsVisible) {
                                marker.setLabel({
                                    content: createLabelContent(droneData),
                                    direction: 'top'
                                });
                            }
                        }
                    }
                    console.log('✅ 逆地理编码成功: ID=' + droneId + ', 地址=' + address);
                } else {
                    console.error('❌ 逆地理编码失败: ID=' + droneId);
                }
            });
        });
    }
    
    // 创建无人机标记（使用绿色定位标点）
    function createDroneMarker(drone, lng, lat) {
        // 使用绿色定位标点
        const marker = new AMap.Marker({
            position: [lng, lat],
            content: createGreenMarkerContent(),
            offset: new AMap.Pixel(-16, -16),
            title: '🚁 ' + drone.droneCode + ' - ' + getStatusText(drone.status),
            extData: drone,  // 保存无人机数据以便切换时获取
            // 根据 labelsVisible 状态决定是否显示标签
            label: labelsVisible ? {
                content: createLabelContent(drone),
                direction: 'top'
            } : null,
            zIndex: 100  // 初始 z-index
        });
        
        // 点击标记置顶
        marker.on('click', function() {
            marker.setTop(true);  // 置顶当前标记
            marker.setzIndex(999);  // 提高 z-index
            console.log('📌 标记已置顶: ' + drone.droneCode);
            
            // 移除详情弹窗
            // showDroneInfo(drone);
        });
        
        return marker;
    }
    
    // 获取状态文本
    function getStatusText(status) {
        console.log('🔍 获取状态文本，输入值:', status, '类型:', typeof status);
        
        // 处理 null 或 undefined
        if (status === null || status === undefined) {
            return '未知';
        }
        
        const statusMap = {
            0: '空闲',
            1: '忙碌',
            2: '故障',
            3: '维护中'
        };
        
        const result = statusMap[status];
        console.log('🔍 状态映射结果:', result);
        
        return result || '未知';
    }
    
    // 显示无人机详情
    function showDroneInfo(drone) {
        const statusText = getStatusText(drone.status);
        const updateTime = drone.updateTime ? new Date(drone.updateTime).toLocaleString() : '-';
        const lng = drone.longitude ? drone.longitude.toFixed(6) : '-';
        const lat = drone.latitude ? drone.latitude.toFixed(6) : '-';
        
        alert('无人机详情\n\n' +
              '编号: ' + drone.droneCode + '\n' +
              'ID: ' + drone.id + '\n' +
              '状态: ' + statusText + '\n' +
              '位置: ' + (drone.address || '未知') + '\n' +
              '经度: ' + lng + '\n' +
              '纬度: ' + lat + '\n' +
              '更新时间: ' + updateTime);
    }
    
    // 更新统计信息
    function updateStats(count) {
        const statsElement = document.getElementById('mapStats');
        if (statsElement) {
            const num = count ? count : 0;
            const text = '在线无人机: ' + num + ' 架';
            statsElement.innerText = text;
            statsElement.style.display = 'inline';
            statsElement.style.visibility = 'visible';
            console.log('✅ 统计已更新: ' + text);
        } else {
            console.error('❌ 找不到 mapStats 元素');
        }
    }
    
    // 页面加载完成后初始化
    window.onload = function() {
        initMap();
    };
</script>

</body>
</html>