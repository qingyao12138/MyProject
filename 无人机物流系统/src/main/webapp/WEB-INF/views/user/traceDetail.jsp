<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
  <title>物流轨迹 - 无人机货物运送系统</title>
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
    .container, .header {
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
    .container {
      max-width: 1200px;
      margin: 32px auto;
      padding: 0 32px;
    }

    .page-title {
      color: #1d1d1f;
      font-size: 24px;
      font-weight: 600;
      margin-bottom: 32px;
      text-align: center;
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 10px;
    }

    .page-title i {
      color: #3b82f6;
      font-size: 28px;
    }
    /* 运单信息卡片 */
    .info-card {
      background: rgba(255, 255, 255, 0.92);
      backdrop-filter: blur(2px);
      border-radius: 24px;
      padding: 32px;
      margin-bottom: 32px;
      border: 1px solid rgba(233, 233, 239, 0.6);
    }

    .info-title {
      color: #1d1d1f;
      font-size: 18px;
      font-weight: 600;
      margin-bottom: 24px;
      padding-bottom: 16px;
      border-bottom: 1px solid rgba(240, 240, 242, 0.8);
      display: flex;
      align-items: center;
      gap: 8px;
    }

    .info-title i {
      color: #3b82f6;
    }
    .info-row {
      display: flex;
      flex-wrap: wrap;
      gap: 32px;
      margin-bottom: 16px;
    }

    .info-item {
      flex: 1;
      min-width: 250px;
    }

    .info-item label {
      color: #6c6c70;
      font-size: 14px;
      margin-bottom: 6px;
      display: block;
      font-weight: 500;
    }

    .info-item .value {
      color: #1d1d1f;
      font-size: 15px;
      font-weight: 500;
    }

    /* 无人机名称可点击样式 */
    .drone-name-link {
      color: #3b82f6 !important;
      cursor: pointer;
      transition: all 0.2s;
      text-decoration: underline dotted;
    }

    .drone-name-link:hover {
      color: #2563eb !important;
      text-decoration: underline;
    }

    /* 实时位置模拟 */
    .location-card {
      background: rgba(255, 255, 255, 0.92);
      backdrop-filter: blur(2px);
      border-radius: 24px;
      padding: 32px;
      margin-bottom: 32px;
      border: 1px solid rgba(233, 233, 239, 0.6);
    }

    .location-title {
      color: #1d1d1f;
      font-size: 18px;
      font-weight: 600;
      margin-bottom: 20px;
      padding-bottom: 16px;
      border-bottom: 1px solid rgba(240, 240, 242, 0.8);
      display: flex;
      align-items: center;
      gap: 8px;
    }

    .location-title i {
      color: #3b82f6;
    }
    .location-map {
      width: 100%;
      height: 300px;
      background: linear-gradient(135deg, rgba(59, 130, 246, 0.1) 0%, rgba(245, 245, 247, 0.5) 100%);
      border-radius: 16px;
      position: relative;
      overflow: hidden;
      margin-bottom: 20px;
      border: 1px solid rgba(233, 233, 239, 0.3);
    }

    .drone-icon {
      position: absolute;
      top: 50%;
      left: 30%;
      transform: translate(-50%, -50%);
      font-size: 40px;
      color: #3b82f6;
      animation: fly 8s linear infinite;
    }
    @keyframes fly {
      0% { left: 30%; }
      50% { left: 70%; }
      100% { left: 30%; }
    }
    .route-line {
      position: absolute;
      top: 50%;
      left: 30%;
      width: 40%;
      height: 2px;
      background: linear-gradient(90deg, #3b82f6, #60a5fa);
      transform: translateY(-50%);
    }

    .location-info {
      display: flex;
      justify-content: space-between;
      flex-wrap: wrap;
      gap: 20px;
    }

    .location-item {
      flex: 1;
      min-width: 200px;
      text-align: center;
      padding: 16px;
      background: rgba(245, 245, 247, 0.9);
      border-radius: 16px;
      border: 1px solid rgba(240, 240, 242, 0.6);
    }

    .location-item .label {
      color: #6c6c70;
      font-size: 14px;
      margin-bottom: 8px;
    }

    .location-item .value {
      color: #3b82f6;
      font-size: 18px;
      font-weight: 600;
    }
    /* 返回按钮 */
    .back-btn {
      text-align: center;
      margin-top: 32px;
      padding-top: 24px;
      border-top: 1px solid rgba(240, 240, 242, 0.8);
    }

    .back-btn a {
      display: inline-block;
      background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
      color: white;
      padding: 12px 32px;
      border-radius: 36px;
      text-decoration: none;
      font-weight: 500;
      font-size: 15px;
      transition: all 0.2s;
      box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
      border: 2px solid rgba(59, 130, 246, 0.3);
    }

    .back-btn a:hover {
      transform: translateY(-2px);
      box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
      background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
      border-color: #3b82f6;
    }

    /* 无人机详情弹窗样式 */
    .modal-overlay {
      position: fixed;
      top: 0;
      left: 0;
      width: 100%;
      height: 100%;
      background-color: rgba(0, 0, 0, 0.5);
      backdrop-filter: blur(4px);
      z-index: 999;
      display: none;
    }

    .drone-modal {
      position: fixed;
      top: 50%;
      left: 50%;
      transform: translate(-50%, -50%);
      background: rgba(255, 255, 255, 0.98);
      width: 480px;
      border-radius: 24px;
      box-shadow: 0 20px 60px rgba(0, 0, 0, 0.3);
      z-index: 1000;
      display: none;
      overflow: hidden;
      border: 1px solid rgba(233, 233, 239, 0.6);
    }

    .modal-header {
      background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
      color: white;
      padding: 20px 24px;
      font-weight: 600;
      font-size: 18px;
      display: flex;
      justify-content: space-between;
      align-items: center;
    }

    .close-btn {
      background: transparent;
      border: none;
      color: white;
      font-size: 24px;
      cursor: pointer;
      width: 32px;
      height: 32px;
      line-height: 32px;
      text-align: center;
      border-radius: 50%;
      transition: all 0.2s;
    }

    .close-btn:hover {
      background-color: rgba(255, 255, 255, 0.2);
      transform: rotate(90deg);
    }

    .modal-body {
      padding: 28px;
    }

    .drone-info-item {
      display: flex;
      justify-content: space-between;
      padding: 14px 0;
      border-bottom: 1px solid rgba(240, 240, 242, 0.8);
    }

    .drone-info-item:last-child {
      border-bottom: none;
    }

    .drone-info-item .label {
      color: #6c6c70;
      font-size: 14px;
      font-weight: 500;
    }

    .drone-info-item .value {
      color: #1d1d1f;
      font-size: 15px;
      font-weight: 600;
    }
  </style>
  <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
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

<div class="container">
    <h2 class="page-title">
        <i class="fas fa-map-marker-alt"></i> 物流轨迹详情
    </h2>

  <!-- 运单基础信息 -->
  <div class="info-card">
    <div class="info-title">
        <i class="fas fa-info-circle"></i> 运单基础信息
    </div>
    <div class="info-row">
      <div class="info-item">
        <label>运单编号</label>
        <div class="value">${waybill.waybillCode}</div>
      </div>
      <div class="info-item">
        <label>货物名称</label>
        <div class="value">${waybill.goodsName}</div>
      </div>
      <div class="info-item">
        <label>无人机名称</label>
        <div class="value drone-name-link" onclick="showDroneModal()">
          ${droneName}
        </div>
      </div>
    </div>
    <div class="info-row">
      <div class="info-item">
        <label>出发地址</label>
        <div class="value">${waybill.startAddress}</div>
      </div>
      <div class="info-item">
        <label>目的地址</label>
        <div class="value">${waybill.endAddress}</div>
      </div>
      <div class="info-item">
        <label>预计剩余时间</label>
        <div class="value" style="color: #4caf50;">
          <i class="fas fa-clock"></i> ${remainingTime} 分钟
        </div>
      </div>
    </div>
  </div>

  <!-- 实时位置 -->
  <div class="location-card">
    <div class="location-title">
        <i class="fas fa-satellite-dish"></i> 无人机实时位置
    </div>
    <div id="map" class="location-map" style="height: 400px;"></div>
    <div class="location-info">
      <div class="location-item">
        <div class="label">当前位置</div>
        <div class="value" id="currentAddress">加载中...</div>
      </div>
      <div class="location-item">
        <div class="label">经度</div>
        <div class="value" id="currentLng">-</div>
      </div>
      <div class="location-item">
        <div class="label">纬度</div>
        <div class="value" id="currentLat">-</div>
      </div>
      <div class="location-item">
        <div class="label">更新时间</div>
        <div class="value" id="updateTime">-</div>
      </div>
    </div>
  </div>

  <!-- 返回按钮 -->
  <div class="back-btn">
    <a href="${pageContext.request.contextPath}/user/myWaybills">
      <i class="fas fa-arrow-left"></i> 返回我的运单
    </a>
  </div>
</div>

<!-- 无人机详情弹窗（默认隐藏） -->
<div class="modal-overlay" id="modalOverlay" onclick="closeDroneModal()"></div>
<div class="drone-modal" id="droneModal">
  <div class="modal-header">
    <span><i class="fas fa-plane"></i> ${droneName} 详情</span>
    <button class="close-btn" onclick="closeDroneModal()">&times;</button>
  </div>
  <div class="modal-body">
    <div class="drone-info-item">
      <span class="label">无人机型号</span>
      <span class="value">TY-300 物流无人机</span>
    </div>
    <div class="drone-info-item">
      <span class="label">最大载重</span>
      <span class="value">5.0 kg</span>
    </div>
    <div class="drone-info-item">
      <span class="label">最大飞行速度</span>
      <span class="value">80 km/h</span>
    </div>
    <div class="drone-info-item">
      <span class="label">续航里程</span>
      <span class="value">100 km</span>
    </div>
    <div class="drone-info-item">
      <span class="label">当前电量</span>
      <span class="value">78%</span>
    </div>
    <div class="drone-info-item">
      <span class="label">设备状态</span>
      <span class="value" style="color: #4caf50;">正常运行中</span>
    </div>
  </div>
</div>

<!-- 弹窗交互JS -->
<script>
  // 显示无人机详情弹窗
  function showDroneModal() {
    document.getElementById('modalOverlay').style.display = 'block';
    document.getElementById('droneModal').style.display = 'block';
  }

  // 关闭无人机详情弹窗
  function closeDroneModal() {
    document.getElementById('modalOverlay').style.display = 'none';
    document.getElementById('droneModal').style.display = 'none';
  }

  // 点击ESC键关闭弹窗
  document.addEventListener('keydown', function(e) {
    if (e.key === 'Escape') {
      closeDroneModal();
    }
  });

  // 原有搜索重置JS（保留）
  function resetSearch() {
    document.querySelector('input[name="waybillCode"]').value = '';
    document.querySelector('input[name="goodsName"]').value = '';
    document.querySelector('select[name="status"]').selectedIndex = 0;
    document.querySelector('.search-form').submit();
  }
</script>

<!-- 引入高德地图公共库 -->
<script src="${pageContext.request.contextPath}/js/amap-common.js"></script>

<!-- 高德地图实时位置 -->
<script type="text/javascript">
  window._AMapSecurityConfig = {
    securityJsCode: '${amap_security_code}'
  };
</script>
<script type="text/javascript" src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}&callback=initMap"></script>

<script type="text/javascript">
  let map;
  let marker;
  let droneId = ${waybill.droneId != null ? waybill.droneId : 0};
  let contextPath = '${pageContext.request.contextPath}';
  
  console.log('=== 轨迹页面初始化 ===');
  console.log('上下文路径:', contextPath);
  console.log('运单绑定的无人机 ID:', droneId);
  
  // 初始化地图
  function initMap() {
    // 使用公共库初始化
    map = initCommonMap('map', {
      zoom: 15,
      center: [116.397428, 39.90923]
    });
    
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
    
    // 添加标记（使用绿色定位标点）
    marker = new AMap.Marker({
      map: map,
      position: [116.397428, 39.90923],
      content: createGreenMarkerContent(),
      offset: new AMap.Pixel(-16, -16)
    });
    
    console.log('地图 Marker 创建完成');
    
    // 加载无人机位置
    loadDroneLocation();
    
    // 设置定时刷新（每10秒）
    setInterval(loadDroneLocation, 10000);
  }
  
  // 加载无人机位置
  function loadDroneLocation() {
    if (!droneId || droneId === 0) {
      console.warn('⚠️ 运单未分配无人机，无法获取位置');
      document.getElementById('currentAddress').textContent = '未分配无人机';
      return;
    }
    
    let url = contextPath + '/droneLocation/' + droneId;
    console.log('📡 正在请求位置数据...');
    console.log('   请求 URL:', url);
    console.log('   无人机 ID:', droneId);
    
    fetch(url)
      .then(response => {
        console.log('   响应状态:', response.status);
        if (!response.ok) {
          throw new Error('HTTP 错误: ' + response.status);
        }
        return response.json();
      })
      .then(data => {
        console.log('   服务器返回数据:', data);
        if (data.success && data.location) {
          console.log('✅ 位置数据解析成功:', data.location);
          updateLocation(data.location);
        } else {
          console.error('❌ 获取位置失败:', data.message);
          document.getElementById('currentAddress').textContent = data.message || '暂无位置数据';
        }
      })
      .catch(error => {
        console.error('❌ 请求出错:', error);
        document.getElementById('currentAddress').textContent = '连接错误';
      });
  }
  
  // 更新位置显示
  function updateLocation(location) {
    const lng = location.longitude || 116.397428;
    const lat = location.latitude || 39.90923;
    const address = location.address || '未知位置';
    const updateTime = location.updateTime ? new Date(location.updateTime).toLocaleString() : '-';
    
    console.log('📍 更新地图位置:', {经度: lng, 纬度: lat, 地址: address});
    
    // 更新地图标记位置（使用 setPosition 替代 moveTo，避免插件依赖问题）
    if (marker) {
      marker.setPosition([lng, lat]);
      map.setCenter([lng, lat]);
      console.log('✅ 地图标记已更新');
    } else {
      console.error('❌ Marker 未定义，无法更新位置');
    }
    
    // 更新坐标显示
    document.getElementById('currentLng').textContent = lng.toFixed(6);
    document.getElementById('currentLat').textContent = lat.toFixed(6);
    document.getElementById('currentAddress').textContent = address;
    document.getElementById('updateTime').textContent = updateTime;
  }
  
  // 页面加载完成后由 API callback 自动调用 initMap
</script>

</body>
</html>

