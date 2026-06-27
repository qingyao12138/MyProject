<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%
    response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
    response.setHeader("Pragma", "no-cache");
    response.setDateHeader("Expires", 0);
%>
<html>
<head>
    <title>运单轨迹 - V2.0 - <%= System.currentTimeMillis() %></title>
    <script src="https://webapi.amap.com/maps?v=2.0&key=${amap_api_key}"></script>
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {font-family: "Microsoft YaHei", sans-serif; background-color: #f8fbfc; margin: 0; padding: 0;}
        .header {
            background: linear-gradient(135deg, #00acc1 0%, #26c6da 100%);
            color: white;
            padding: 18px 30px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            box-shadow: 0 4px 12px rgba(0, 172, 193, 0.2);
            position: sticky;
            top: 0;
            z-index: 100;
        }
        .header h2 {font-weight: 600; font-size: 20px;}
        .container {max-width: 1400px; width: 95%; margin: 30px auto; padding: 0 20px;}
        .page-title {
            font-size: 24px;
            color: #263238;
            font-weight: 600;
            margin-bottom: 20px;
            display: flex;
            align-items: center;
            gap: 15px;
        }
        .waybill-code-tag {
            display: inline-block;
            padding: 6px 16px;
            background-color: rgba(0, 172, 193, 0.1);
            color: #00acc1;
            border-radius: 20px;
            font-size: 14px;
            font-weight: 600;
        }
        .content-wrapper {
            display: grid;
            grid-template-columns: 1fr 350px;
            gap: 20px;
        }
        .map-container {
            background-color: white;
            border-radius: 12px;
            box-shadow: 0 6px 20px rgba(0, 0, 0, 0.05);
            border: 1px solid #e0f7fa;
            overflow: hidden;
            height: 600px;
            position: relative;
        }
        #mapContainer {width: 100%; height: 100%;}
        .info-panel {display: flex; flex-direction: column; gap: 20px;}
        .card {
            background-color: white;
            padding: 24px;
            border-radius: 12px;
            box-shadow: 0 6px 20px rgba(0, 0, 0, 0.05);
            border: 1px solid #e0f7fa;
        }
        .card-title {
            font-size: 16px;
            font-weight: 600;
            color: #263238;
            margin-bottom: 16px;
            padding-bottom: 12px;
            border-bottom: 2px solid #e0f7fa;
        }
        .info-item {
            margin-bottom: 12px;
            display: flex;
            justify-content: space-between;
            align-items: flex-start;
        }
        .info-label {color: #90a4ae; font-size: 13px; min-width: 80px;}
        .info-value {color: #263238; font-size: 14px; font-weight: 500; text-align: right; flex: 1;}
        .status-badge {
            display: inline-block;
            padding: 4px 12px;
            border-radius: 12px;
            font-size: 13px;
            font-weight: 600;
        }
        .status-badge.normal {background-color: #e8f5e9; color: #2e7d32;}
        .status-badge.danger {background-color: #ffebee; color: #c62828; animation: pulse 2s infinite;}
        @keyframes pulse {0%, 100% { opacity: 1; } 50% { opacity: 0.6; }}
        .deviation-box {
            margin-top: 12px;
            padding: 12px;
            background-color: #f5f5f5;
            border-radius: 8px;
            text-align: center;
        }
        .deviation-box .value {font-size: 24px; font-weight: 700; color: #00acc1;}
        .deviation-box .label {font-size: 12px; color: #90a4ae; margin-top: 4px;}
        .loading-overlay {
            position: absolute;
            top: 0; left: 0; right: 0; bottom: 0;
            background: rgba(255, 255, 255, 0.9);
            display: flex;
            flex-direction: column;
            justify-content: center;
            align-items: center;
            z-index: 1000;
        }
        .loading-spinner {
            width: 50px; height: 50px;
            border: 4px solid #e0f7fa;
            border-top: 4px solid #00acc1;
            border-radius: 50%;
            animation: spin 1s linear infinite;
        }
        @keyframes spin {0% { transform: rotate(0deg); } 100% { transform: rotate(360deg); }}
        .loading-text {margin-top: 16px; color: #00acc1; font-size: 14px;}
        .back-btn {
            display: inline-block;
            margin-top: 20px;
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
        .back-btn:hover {background: rgba(233, 233, 239, 0.9); color: #1d1d1f; transform: translateY(-2px);}
        @media (max-width: 1200px) {
            .content-wrapper {grid-template-columns: 1fr;}
            .map-container {height: 500px;}
        }
    </style>
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<div class="header">
    <h2>无人机货物运送系统 - 运单轨迹</h2>
</div>

<div class="container">
    <div class="page-title">
        <i class="fa fa-map-marker" style="color: #00acc1; font-size: 26px;"></i> 
        运单物流轨迹
        <span class="waybill-code-tag">${waybill.waybillCode}</span>
    </div>

    <div class="content-wrapper">
        <!-- 地图区域 -->
        <div class="map-container">
            <div id="mapContainer"></div>
            <div id="loadingOverlay" class="loading-overlay">
                <div class="loading-spinner"></div>
                <div class="loading-text">正在规划路线并加载无人机位置...</div>
            </div>
        </div>

        <!-- 右侧信息面板 -->
        <div class="info-panel">
            <!-- 运单信息 -->
            <div class="card">
                <div class="card-title">
                    <i class="fa fa-file-text" style="color: #00acc1; margin-right: 8px;"></i>
                    运单信息
                </div>
                <div class="info-item">
                    <span class="info-label">货物名称</span>
                    <span class="info-value">${waybill.goodsName}</span>
                </div>
                <div class="info-item">
                    <span class="info-label">货物重量</span>
                    <span class="info-value">${waybill.goodsWeight} kg</span>
                </div>
                <div class="info-item">
                    <span class="info-label">起点地址</span>
                    <span class="info-value">${waybill.startAddress}</span>
                </div>
                <div class="info-item">
                    <span class="info-label">终点地址</span>
                    <span class="info-value">${waybill.endAddress}</span>
                </div>
                <div class="info-item">
                    <span class="info-label">无人机编号</span>
                    <span class="info-value">${waybill.droneCode}</span>
                </div>
            </div>

            <!-- 无人机状态 -->
            <div class="card">
                <div class="card-title">
                    <i class="fa fa-plane" style="color: #00acc1; margin-right: 8px;"></i>
                    无人机状态
                </div>
                <div class="info-item">
                    <span class="info-label">偏离状态</span>
                    <span id="deviationStatus" class="status-badge normal">
                        <i class="fa fa-check-circle"></i> 正常飞行
                    </span>
                </div>
                <div class="deviation-box">
                    <div class="value" id="deviationValue">0</div>
                    <div class="label">偏离距离 (米)</div>
                </div>
                <div class="info-item" style="margin-top: 16px;">
                    <span class="info-label">当前位置</span>
                    <span class="info-value" id="dronePosition">加载中...</span>
                </div>
                <div class="info-item">
                    <span class="info-label">最后更新</span>
                    <span class="info-value" id="lastUpdateTime">--</span>
                </div>
            </div>

            <!-- 返回按钮 -->
            <a href="${pageContext.request.contextPath}/admin/allWaybills" class="back-btn">
                <i class="fa fa-arrow-left"></i> 返回运单列表
            </a>
        </div>
    </div>
</div>

<script src="https://cdn.bootcdn.net/ajax/libs/jquery/3.6.0/jquery.min.js"></script>
<script>
$(function() {
    console.log('========================================');
    console.log('=== 新版轨迹页面 V2.0 ===');
    console.log('========================================');
    console.log('时间戳:', new Date().toISOString());
    console.log('运单ID:', ${waybill.id});
    console.log('无人机ID:', ${waybill.droneId});
    console.log('起点地址:', '${waybill.startAddress}');
    console.log('终点地址:', '${waybill.endAddress}');
    
    const droneId = ${waybill.droneId};
    const startAddress = '${waybill.startAddress}';
    const endAddress = '${waybill.endAddress}';
    
    let map = null;
    let routePath = [];
    let startMarker = null;
    let endMarker = null;
    let droneMarker = null;
    
    // 初始化地图
    console.log('🗺️ 初始化地图...');
    map = new AMap.Map('mapContainer', {
        zoom: 13,
        center: [108.9398, 34.3416],
        mapStyle: 'amap://styles/light'
    });
    console.log('✅ 地图初始化完成');
    
    // 地理编码
    function geocode(address, callback) {
        console.log('📍 地理编码:', address);
        AMap.plugin('AMap.Geocoder', function() {
            const geocoder = new AMap.Geocoder({city: '全国'});
            geocoder.getLocation(address, function(status, result) {
                if (status === 'complete' && result.geocodes && result.geocodes.length > 0) {
                    const location = result.geocodes[0].location;
                    console.log('✅ 地理编码成功:', address, '->', location);
                    callback(location);
                } else {
                    console.error('❌ 地理编码失败:', address, status, result);
                    callback(null);
                }
            });
        });
    }
    
    // 规划驾车路线
    function planRoute(start, end) {
        console.log('🚗 规划驾车路线:', start, '->', end);
        AMap.plugin('AMap.Driving', function() {
            console.log('✅ AMap.Driving 插件加载成功');
            const driving = new AMap.Driving({
                map: map,
                policy: AMap.DrivingPolicy.LEAST_TIME,
                hideMarkers: true
            });
            
            driving.search(start, end, function(status, result) {
                console.log('📋 路线规划结果:', status, result);
                
                if (status === 'complete' && result.routes && result.routes.length > 0) {
                    routePath = result.routes[0].steps.reduce((path, step) => {
                        return path.concat(step.path);
                    }, []);
                    
                    console.log('✅ 路线规划成功，共', routePath.length, '个点');
                    $('#loadingOverlay').fadeOut();
                    
                    // 添加起点和终点标记
                    startMarker = new AMap.Marker({
                        position: start,
                        label: {
                            content: '<div style="background:#4CAF50;color:white;padding:4px 12px;border-radius:12px;">起点</div>',
                            direction: 'top'
                        }
                    });
                    map.add(startMarker);
                    
                    endMarker = new AMap.Marker({
                        position: end,
                        label: {
                            content: '<div style="background:#f44336;color:white;padding:4px 12px;border-radius:12px;">终点</div>',
                            direction: 'top'
                        }
                    });
                    map.add(endMarker);
                    
                    map.setFitView([startMarker, endMarker], false, [50, 50, 50, 50]);
                    
                    // 开始追踪无人机
                    trackDrone();
                } else {
                    console.error('❌ 路线规划失败:', status, result);
                    $('#loadingOverlay').html('<div class="loading-text" style="color: #c62828;">路线规划失败：' + (result ? result.info : '未知错误') + '</div>');
                }
            });
        });
    }
    
    // 计算偏离距离
    function calculateDeviation(dronePos) {
        if (routePath.length === 0) return 0;
        
        let minDist = Infinity;
        
        for (let i = 0; i < routePath.length - 1; i++) {
            const p1 = routePath[i];
            const p2 = routePath[i + 1];
            const dist = pointToLineDistance(dronePos, p1, p2);
            if (dist < minDist) minDist = dist;
        }
        
        return minDist;
    }
    
    // 点到线段距离
    function pointToLineDistance(point, lineStart, lineEnd) {
        const x = point[0], y = point[1];
        const x1 = lineStart[0], y1 = lineStart[1];
        const x2 = lineEnd[0], y2 = lineEnd[1];
        
        const A = x - x1;
        const B = y - y1;
        const C = x2 - x1;
        const D = y2 - y1;
        
        const dot = A * C + B * D;
        const lenSq = C * C + D * D;
        let param = lenSq !== 0 ? dot / lenSq : -1;
        
        let xx, yy;
        if (param < 0) { xx = x1; yy = y1; }
        else if (param > 1) { xx = x2; yy = y2; }
        else { xx = x1 + param * C; yy = y1 + param * D; }
        
        const dx = x - xx;
        const dy = y - yy;
        
        return Math.sqrt(dx * dx + dy * dy) * 111000; // 转米
    }
    
    // 更新无人机标记
    function updateDroneMarker(lngLat, address) {
        if (!droneMarker) {
            droneMarker = new AMap.Marker({
                position: lngLat,
                icon: new AMap.Icon({
                    size: new AMap.Size(36, 36),
                    image: 'data:image/svg+xml;base64,PHN2ZyB3aWR0aD0iMzYiIGhlaWdodD0iMzYiIHZpZXdCb3g9IjAgMCAzNiAzNiIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj48Y2lyY2xlIGN4PSIxOCIgY3k9IjE4IiByPSIxOCIgZmlsbD0iIzIxOTZGMyIvPjxwYXRoIGQ9Ik0xOCA2QzE0LjcgNiAxMiA4LjcgMTIgMTJjMCAyLjIgMS4yIDQuMiAzIDUuM0wxOCAyMmwzLTQuN2MxLjgtMS4xIDMtMy4xIDMtNS4zYzAtMy4zLTIuNy02LTYtNnoiIGZpbGw9IndoaXRlIi8+PC9zdmc+',
                    imageSize: new AMap.Size(36, 36)
                }),
                offset: new AMap.Pixel(-18, -18)
            });
            map.add(droneMarker);
        } else {
            droneMarker.setPosition(lngLat);
        }
        $('#dronePosition').text(address || '定位中...');
    }
    
    // 更新偏离显示
    function updateDeviationDisplay(distance) {
        const dist = Math.round(distance);
        $('#deviationValue').text(dist);
        
        const status = $('#deviationStatus');
        if (distance > 500) {
            status.removeClass('normal').addClass('danger');
            status.html('<i class="fa fa-exclamation-circle"></i> 偏离航线');
        } else {
            status.removeClass('danger').addClass('normal');
            status.html('<i class="fa fa-check-circle"></i> 正常飞行');
        }
    }
    
    // 追踪无人机
    function trackDrone() {
        fetchDronePosition();
        setInterval(fetchDronePosition, 10000);
    }
    
    // 获取无人机位置
    function fetchDronePosition() {
        const url = '${pageContext.request.contextPath}/admin/api/dronePosition/' + droneId;
        console.log('📡 [V2.0] 请求新接口:', url);
        
        $.ajax({
            url: url,
            type: 'GET',
            dataType: 'json',
            success: function(res) {
                console.log('📥 [V2.0] 响应数据:', res);
                if (res.success && res.data) {
                    const drone = res.data;
                    const lngLat = [drone.longitude, drone.latitude];
                    updateDroneMarker(lngLat, drone.address);
                    
                    const deviation = calculateDeviation(lngLat);
                    updateDeviationDisplay(deviation);
                    
                    if (drone.updateTime) {
                        $('#lastUpdateTime').text(new Date(drone.updateTime).toLocaleString('zh-CN'));
                    }
                    console.log('✅ 无人机位置:', lngLat, '偏离:', Math.round(deviation), '米');
                } else {
                    console.warn('⚠️ 无无人机位置数据');
                    $('#dronePosition').text('暂无位置数据');
                }
            },
            error: function(xhr, status, error) {
                console.error('❌ 获取无人机位置失败:', status, error);
                $('#dronePosition').text('获取失败');
            }
        });
    }
    
    // 启动流程
    console.log('🚀 开始初始化流程...');
    geocode(startAddress, function(startLngLat) {
        if (!startLngLat) {
            $('#loadingOverlay').html('<div class="loading-text" style="color: #c62828;">起点解析失败</div>');
            return;
        }
        
        geocode(endAddress, function(endLngLat) {
            if (!endLngLat) {
                $('#loadingOverlay').html('<div class="loading-text" style="color: #c62828;">终点解析失败</div>');
                return;
            }
            
            planRoute(startLngLat, endLngLat);
        });
    });
});
</script>
</body>
</html>
