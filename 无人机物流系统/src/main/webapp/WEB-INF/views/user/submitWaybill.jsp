<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>提交运单 - 无人机货物运送系统</title>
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
            padding: 32px;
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

        .page-title, .form-container {
            position: relative;
            z-index: 1;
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

        .form-container {
            max-width: 900px;
            margin: 0 auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            padding: 40px;
            border-radius: 24px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .form-row {
            margin: 24px 0;
            display: flex;
            align-items: center;
            gap: 16px;
            padding: 0;
        }

        .form-row label {
            font-weight: 600;
            color: #1d1d1f;
            min-width: 100px;
            font-size: 14px;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .form-row label i {
            color: #3b82f6;
            font-size: 16px;
        }

        .form-row input,
        .form-row select {
            flex: 1;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.9);
        }

        .form-row input:focus,
        .form-row select:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        /* 地图相关样式 */
        .map-container {
            margin: 0 0 24px 0;
            border: none;
            border-radius: 0;
            overflow: hidden;
            background: transparent;
        }

        #container {
            width: 100%;
            height: 400px;
        }

        .map-toolbar {
            display: none;
        }

        .location-btn {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            padding: 8px 16px;
            border-radius: 36px;
            cursor: pointer;
            font-size: 13px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 6px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .location-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .location-btn:active {
            transform: translateY(0);
        }

        .submit-btn {
            width: 100%;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 14px;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            margin-top: 20px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .submit-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .submit-btn:active {
            transform: translateY(-1px);
        }

        .submit-btn i {
            margin-right: 8px;
        }

        /* 预估价格样式 */
        .price-row {
            margin: 24px 0;
            padding: 20px;
            background: rgba(245, 245, 247, 0.5);
            border-radius: 16px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            border: 1px solid rgba(240, 240, 242, 0.6);
        }

        .price-label {
            font-size: 14px;
            color: #1d1d1f;
            font-weight: 600;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .price-label i {
            color: #3b82f6;
            font-size: 18px;
        }

        .price-value {
            font-size: 24px;
            color: #4caf50;
            font-weight: 700;
        }

        .msg-box {
            max-width: 900px;
            margin: 20px auto;
            padding: 14px 20px;
            border-radius: 16px;
            text-align: center;
            font-size: 14px;
            font-weight: 500;
            border: 1px solid;
        }

        .error-msg {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            border-color: rgba(233, 30, 99, 0.2);
            display: ${empty msg ? 'none' : 'block'};
        }

        .success-msg {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            border-color: rgba(76, 175, 80, 0.2);
            display: ${empty successMsg ? 'none' : 'block'};
        }

        .success-msg {
            color: #07c160;
            background: #f0fdf4;
            border-color: #dcfce7;
            display: ${empty successMsg ? 'none' : 'block'};
        }

        .back-link {
            text-align: center;
            margin-top: 30px;
            padding-top: 20px;
            border-top: 1px solid #e8e8e8;
        }

        .back-link a {
            color: #07c160;
            text-decoration: none;
            font-weight: 600;
            font-size: 15px;
            padding: 12px 24px;
            border-radius: 8px;
            transition: all 0.3s;
            display: inline-block;
            border: 2px solid #07c160;
            background: white;
            box-shadow: 0 2px 8px rgba(7, 193, 96, 0.08);
        }

        .back-link a:hover {
            color: white;
            background: linear-gradient(135deg, #07c160 0%, #10ad68 100%);
            border-color: #07c160;
            transform: translateY(-3px);
            box-shadow: 0 6px 16px rgba(7, 193, 96, 0.3);
        }

        .back-link a:active {
            transform: translateY(-1px);
        }

        .back-link a i {
            margin-right: 8px;
            font-size: 16px;
            transition: transform 0.3s;
        }

        .back-link a:hover i {
            transform: translateX(-3px);
        }

        /* 计费说明提示 */
        .fee-tip {
            font-size: 13px;
            color: #78909c;
            text-align: right;
            margin-top: 8px;
            font-style: italic;
            padding: 8px 15px;
            background: #f5f5f5;
            border-radius: 6px;
        }

        /* 无人机类型提示样式 */
        .drone-type-tip {
            font-size: 13px;
            color: #333;
            background: #f7f7f7;
            padding: 12px 16px;
            border-radius: 8px;
            margin-top: -8px;
            margin-bottom: 20px;
            margin-left: 115px;
            border-left: 3px solid #07c160;
        }

        .drone-type-tip i {
            margin-right: 6px;
            font-size: 16px;
        }

        /* 地址联想下拉框样式 - 类似高德地图搜索建议 */
        .amap-suggestion-panel {
            position: absolute;
            top: 100%;
            left: 0;
            right: 0;
            z-index: 9999;
            background: white;
            border-radius: 8px;
            box-shadow: 0 4px 16px rgba(0, 0, 0, 0.15);
            max-height: 400px;
            overflow-y: auto;
            margin-top: 8px;
            border: 1px solid #e0e0e0;
        }

        .amap-suggestion-item {
            padding: 12px 16px;
            cursor: pointer;
            border-bottom: 1px solid #f0f0f0;
            transition: background-color 0.2s;
        }

        .amap-suggestion-item:last-child {
            border-bottom: none;
        }

        .amap-suggestion-item:hover {
            background-color: #f5f5f5;
        }

        .amap-suggestion-item.active {
            background-color: #e8f4ff;
        }

        .suggestion-name {
            font-size: 15px;
            color: #333;
            font-weight: 500;
            margin-bottom: 4px;
        }

        .suggestion-name .highlight {
            color: #00acc1;
        }

        .suggestion-address {
            font-size: 13px;
            color: #999;
            margin-top: 4px;
            line-height: 1.4;
        }

        .suggestion-district {
            display: inline-block;
            font-size: 12px;
            color: #666;
            background: #f0f0f0;
            padding: 2px 6px;
            border-radius: 3px;
            margin-right: 6px;
        }

        .suggestion-type {
            display: inline-block;
            font-size: 12px;
            color: #999;
            margin-left: 8px;
        }

        .suggestion-location-icon {
            display: inline-block;
            width: 6px;
            height: 6px;
            background: #00acc1;
            border-radius: 50%;
            margin-right: 8px;
        }

        /* 地址选择区域优化 */
        .address-group {
            display: flex;
            gap: 8px;
            flex: 1;
            position: relative;
        }

        .address-select-wrapper {
            position: relative;
            flex: 1;
        }

        .address-input-group {
            display: flex;
            gap: 6px;
            align-items: center;
        }

        .address-input-group input {
            flex: 1;
        }

        .search-btn {
            padding: 10px 16px !important;
            background: linear-gradient(135deg, #00acc1 0%, #26c6da 100%) !important;
            color: white !important;
            border: none !important;
            border-radius: 6px !important;
            cursor: pointer !important;
            font-weight: 500 !important;
            transition: all 0.3s !important;
            white-space: nowrap;
            display: flex;
            align-items: center;
            gap: 4px;
        }

        .search-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(0, 172, 193, 0.3) !important;
        }

        .search-btn:active {
            transform: translateY(0);
        }

        .form-select.address-select {
            min-width: 90px;
            flex: none;
            cursor: pointer;
        }

        .form-select.address-select:hover {
            border-color: #26c6da;
        }

        /* 标签美化 */
        .form-row label {
            display: flex;
            align-items: center;
            gap: 6px;
            min-width: 90px;
        }

        .form-row label i {
            font-size: 16px;
            color: #00acc1;
        }

        /* 输入框组容器 */
        .input-group {
            display: flex;
            gap: 6px;
            align-items: center;
        }

        /* 下拉框箭头优化 */
        .form-select {
            cursor: pointer;
        }

        .form-select option {
            padding: 8px;
        }

        /* 地址联想容器样式 */
        #startAutocompleteOutput,
        #endAutocompleteOutput {
            background: white;
            border: 1px solid #e0f7fa;
            border-radius: 6px;
            box-shadow: 0 4px 12px rgba(0, 172, 193, 0.15);
            max-height: 280px;
            overflow-y: auto;
        }

        /* 滚动条美化 */
        #startAutocompleteOutput::-webkit-scrollbar,
        #endAutocompleteOutput::-webkit-scrollbar {
            width: 6px;
        }

        #startAutocompleteOutput::-webkit-scrollbar-track,
        #endAutocompleteOutput::-webkit-scrollbar-track {
            background: #f5f5f5;
            border-radius: 3px;
        }

        #startAutocompleteOutput::-webkit-scrollbar-thumb,
        #endAutocompleteOutput::-webkit-scrollbar-thumb {
            background: #b2ebf2;
            border-radius: 3px;
        }

        #startAutocompleteOutput::-webkit-scrollbar-thumb:hover,
        #endAutocompleteOutput::-webkit-scrollbar-thumb:hover {
            background: #80deea;
        }

        /* 地图选择按钮 */
        .map-select-btn {
            padding: 10px 14px;
            background: linear-gradient(135deg, #00acc1 0%, #26c6da 100%);
            color: white;
            border: none;
            border-radius: 6px;
            cursor: pointer;
            font-weight: 500;
            transition: all 0.3s;
            display: flex;
            align-items: center;
            gap: 6px;
        }

        .map-select-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(0, 172, 193, 0.3);
        }

        /* 大地图容器 */
        .main-map-container {
            margin: 0 0 24px 0;
            border: none;
            border-radius: 0;
            overflow: hidden;
            background: transparent;
        }

        #mainMapContainer {
            width: 100%;
            height: 500px;
        }

        .main-map-toolbar {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 10px;
            padding: 10px;
            background: #f5f5f5;
            border-radius: 6px;
        }

        .map-controls {
            display: flex;
            gap: 10px;
        }

        .map-mode-btn {
            background: linear-gradient(135deg, #f0f0f0 0%, #e0e0e0 100%);
            color: #666;
            border: 2px solid #d0d0d0;
            padding: 10px 20px;
            border-radius: 8px;
            cursor: pointer;
            font-size: 14px;
            font-weight: 600;
            transition: all 0.3s;
            display: flex;
            align-items: center;
            gap: 8px;
            box-shadow: 0 2px 4px rgba(0, 0, 0, 0.05);
        }

        .map-mode-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 8px rgba(0, 0, 0, 0.1);
            background: linear-gradient(135deg, #e8f4ff 0%, #d0e8ff 100%);
            border-color: #00acc1;
            color: #00acc1;
        }

        .map-mode-btn.active {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border-color: #3b82f6;
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }

        .map-mode-btn.active i {
            color: white;
        }

        /* 地址栏的获取当前位置按钮 */
        .location-input-btn {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            padding: 10px 14px;
            border-radius: 36px;
            cursor: pointer;
            font-size: 13px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 6px;
            white-space: nowrap;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .location-input-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .location-input-btn:active {
            transform: translateY(0);
        }

    </style>
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
    <!-- 引入 jQuery -->
    <script src="https://cdn.bootcdn.net/ajax/libs/jquery/3.6.0/jquery.min.js"></script>
    <!-- 引入高德地图公共库 -->
    <script src="${pageContext.request.contextPath}/js/amap-common.js"></script>
    
    <script type="text/javascript">
        // 配置安全密钥（注意：是 _AMapSecurityConfig 不是 _AMAP_SECURITY_CONFIG）
        window._AMapSecurityConfig = {
            securityJsCode: '${amap_security_code}'
        };
        console.log('🔑 安全密钥已配置');
    </script>
    <script type="text/javascript" src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}&plugin=AMap.Geocoder,AMap.Geolocation,AMap.DistrictSearch,AMap.Autocomplete,AMap.PlaceSearch"></script>
</head>
<body>
<h2 class="page-title">
    <i class="fas fa-file-invoice"></i> 提交货物运单
</h2>

<div class="form-container">
    <form action="${pageContext.request.contextPath}/user/submitWaybill" method="post">
        <!-- 地图区域 - 移到最前面 -->
        <div class="form-row" style="flex-direction: column; align-items: stretch;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px;">
                <label style="min-width: auto; margin: 0;"><i class="fa fa-map-marker"></i> 请在地图上选择出发地和目的地</label>
                <div class="map-controls">
                    <button type="button" id="btnModeStart" class="map-mode-btn active" onclick="setMapMode('start')">
                        <i class="fa fa-circle-o"></i> 设置出发地
                    </button>
                    <button type="button" id="btnModeEnd" class="map-mode-btn" onclick="setMapMode('end')">
                        <i class="fa fa-circle-o"></i> 设置目的地
                    </button>
                </div>
            </div>
            <div class="main-map-container">
                <div id="mainMapContainer"></div>
            </div>
            <div style="margin-top: 10px; padding: 12px 16px; background: rgba(59, 130, 246, 0.1); border-radius: 12px; border-left: 3px solid #3b82f6;">
                <i class="fas fa-info-circle" style="color: #3b82f6;"></i>
                <span style="font-size: 13px; color: #1d1d1f;">点击上方按钮切换模式，然后在地图上点击即可标记位置</span>
            </div>
        </div>

        <!-- 货物信息 -->
        <div class="form-row">
            <label><i class="fa fa-cube"></i> 货物名称：</label>
            <input type="text" name="goodsName" placeholder="请输入货物名称（如：电子产品、食品）" required>
        </div>

        <div class="form-row">
            <label><i class="fa fa-balance-scale"></i> 货物重量 (kg)：</label>
            <input type="number" name="goodsWeight" id="goodsWeight" step="0.1" min="0.1" max="100" placeholder="请输入货物重量（kg）" required oninput="checkWeight(this)" onkeyup="this.value = this.value.replace(/^(\d+\.?\d{0,1}).*$/, '$1');">
        </div>


        <div class="form-row">
            <label><i class="fa fa-map-marker"></i> 出发地址：</label>
            <div class="address-group">
                <select id="startProvince" class="form-select address-select" style="width: 100px;">
                    <option value="">省份</option>
                </select>
                <select id="startCity" class="form-select address-select" style="width: 100px;">
                    <option value="">城市</option>
                </select>
                <select id="startDistrict" class="form-select address-select" style="width: 100px;">
                    <option value="">区县</option>
                </select>
                <div class="address-select-wrapper" style="position: relative; flex: 1;">
                    <div style="display: flex; gap: 6px;">
                        <input type="text" id="startDetail" placeholder="详细地址（街道、门牌号），输入后自动搜索" style="flex: 1; padding: 10px 12px; border: 1px solid #e0e0e0; border-radius: 6px; font-size: 14px; box-sizing: border-box; background-color: #f7f7f7;">
                        <button type="button" class="location-input-btn" onclick="getInputLocation('start')">
                            <i class="fa fa-crosshairs"></i> 当前位置
                        </button>
                    </div>
                    <div id="startSuggestionPanel" class="amap-suggestion-panel" style="display: none;"></div>
                </div>
            </div>
            <input type="hidden" name="startAddress" id="startAddress">
            <input type="hidden" name="startLngLat" id="startLngLat">
            <input type="hidden" name="startAdcode" id="startAdcode">
        </div>

        <div class="form-row">
            <label><i class="fa fa-flag"></i> 目的地址：</label>
            <div class="address-group">
                <select id="endProvince" class="form-select address-select" style="width: 100px;">
                    <option value="">省份</option>
                </select>
                <select id="endCity" class="form-select address-select" style="width: 100px;">
                    <option value="">城市</option>
                </select>
                <select id="endDistrict" class="form-select address-select" style="width: 100px;">
                    <option value="">区县</option>
                </select>
                <div class="address-select-wrapper" style="position: relative; flex: 1;">
                    <div style="display: flex; gap: 6px;">
                        <input type="text" id="endDetail" placeholder="详细地址（街道、门牌号），输入后自动搜索" style="flex: 1; padding: 10px 12px; border: 1px solid #e0e0e0; border-radius: 6px; font-size: 14px; box-sizing: border-box; background-color: #f7f7f7;">
                        <button type="button" class="location-input-btn" onclick="getInputLocation('end')">
                            <i class="fa fa-crosshairs"></i> 当前位置
                        </button>
                    </div>
                    <div id="endSuggestionPanel" class="amap-suggestion-panel" style="display: none;"></div>
                </div>
            </div>
            <input type="hidden" name="endAddress" id="endAddress">
            <input type="hidden" name="endLngLat" id="endLngLat">
            <input type="hidden" name="endAdcode" id="endAdcode">
        </div>

        <!-- 可选：新增距离输入框（更精准，替代地址长度模拟） -->
        <div class="form-row">
            <label><i class="fa fa-road"></i> 运送距离 (km)：</label>
            <input type="number" id="distance" step="0.1" min="0.1" placeholder="系统将自动计算距离" readonly>
        </div>

        <!-- 加急选项 -->
        <div class="form-row">
            <label><i class="fa fa-bolt"></i> 配送方式：</label>
            <select name="isUrgent" id="isUrgent" class="form-select">
                <option value="0">普通配送</option>
                <option value="1">加急配送</option>
            </select>
        </div>

        <!-- 预估价格展示区域 -->
        <div class="price-row">
            <div class="price-label"><i class="fa fa-yen"></i> 预估价格：</div>
            <div id="estimatedPrice" class="price-value">¥ 0.00</div>
        </div>
        <div class="fee-tip">计费规则：起步费用 + 里程单价 + 重量单价（应急加价 50%）</div>

        <!-- 隐藏域：传递预估价格到后端 -->
        <input type="hidden" name="estimatedPrice" id="estimatedPriceInput">


        <button type="submit" class="submit-btn">
            <i class="fa fa-paper-plane"></i> 提交运单
        </button>
    </form>
</div>



<div class="back-link">
    <a href="${pageContext.request.contextPath}/user/index">
        <i class="fa fa-arrow-left"></i> 返回用户首页
    </a>
</div>

<script>
    // 验证货物重量
    function checkWeight(input) {
        var weight = parseFloat(input.value);
        if (weight > 100) {
            alert('⚠️ 货物重量不能超过 100kg，请输入有效的重量值');
            input.value = '';
            input.focus();
        }
    }

    // WebSocket 实时位置接收
    var locationWs = null;
    var currentUserId = ${loginUser.id};
    
    function initLocationWebSocket() {
        var wsProtocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        var wsUrl = wsProtocol + '//' + window.location.host + '${pageContext.request.contextPath}/ws/location/' + currentUserId;
        
        console.log('🔌 正在连接位置 WebSocket:', wsUrl);
        
        locationWs = new WebSocket(wsUrl);
        
        locationWs.onopen = function() {
            console.log('✅ 位置 WebSocket 连接成功');
        };
        
        locationWs.onmessage = function(event) {
            var data = JSON.parse(event.data);
            console.log('📍 收到实时位置:', data);
            
            if (data.type === 'realtimeLocation' || data.type === 'broadcastLocation') {
                handleRealtimeLocation(data);
            }
        };
        
        locationWs.onclose = function() {
            console.log('❌ 位置 WebSocket 连接关闭，3秒后重连...');
            setTimeout(initLocationWebSocket, 3000);
        };
        
        locationWs.onerror = function(error) {
            console.error('位置 WebSocket 错误:', error);
        };
    }
    
    function handleRealtimeLocation(data) {
        var longitude = data.longitude;
        var latitude = data.latitude;
        var address = data.address;
        
        console.log('🗺️ 处理实时位置:', longitude, latitude, address);
        
        if (currentMapMode === 'start') {
            fillAddressFields('start', longitude, latitude, address);
        } else {
            fillAddressFields('end', longitude, latitude, address);
        }
    }
    
    function fillAddressFields(prefix, lng, lat, address) {
        $('#' + prefix + 'LngLat').val(lng + ',' + lat);
        
        if (address) {
            parseAddressToInput(prefix, address);
        }
        
        var lnglat = new AMap.LngLat(lng, lat);
        
        if (prefix === 'start') {
            if (startMarker) {
                startMarker.setPosition(lnglat);
            } else {
                // 使用绿色定位标点
                startMarker = new AMap.Marker({
                    position: lnglat,
                    map: mainMap,
                    content: createGreenMarkerContent(),
                    offset: new AMap.Pixel(-16, -16)
                });
            }
        } else {
            if (endMarker) {
                endMarker.setPosition(lnglat);
            } else {
                // 使用红色定位标点
                endMarker = new AMap.Marker({
                    position: lnglat,
                    map: mainMap,
                    content: createRedMarkerContent(),
                    offset: new AMap.Pixel(-16, -16)
                });
            }
        }
        
        mainMap.setCenter(lnglat);
        mainMap.setZoom(16);
        
        calculateDistance();
        
        showNotification('✅ 已接收到手机实时位置！');
    }
    
    function parseAddressToInput(prefix, address) {
        console.log('解析地址:', address);
        $('#' + prefix + 'Detail').val(address);
    }
    
    function showNotification(message) {
        // 创建通知元素
        var notification = $('<div style="position: fixed; top: 20px; right: 20px; background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 15px 25px; border-radius: 10px; box-shadow: 0 10px 30px rgba(0,0,0,0.3); z-index: 99999; font-weight: 600; animation: slideIn 0.3s ease;">' + message + '</div>');
        $('body').append(notification);
        
        // 添加动画样式
        if (!$('#notificationStyle').length) {
            $('head').append('<style id="notificationStyle">@keyframes slideIn { from { transform: translateX(400px); opacity: 0; } to { transform: translateX(0); opacity: 1; } }</style>');
        }
        
        // 3秒后自动消失
        setTimeout(function() {
            notification.fadeOut(300, function() {
                $(this).remove();
            });
        }, 3000);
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

    // 创建红色定位标点（带白色边框和定位图标）
    function createRedMarkerContent() {
        return '<div style="' +
            'background: #fa5151;' +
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
    
    // 高德地图相关变量
    var mainMap;  // 主地图
    var geolocation;
    var geocoder;  // 将在 plugin 加载后初始化
    var districtSearch; // 行政区划查询
    var mainMarker;  // 当前选中的标记
    var startMarker;  // 出发地标记
    var endMarker;    // 目的地标记
    var startAutocomplete; // 出发地地址联想
    var endAutocomplete;   // 目的地地址联想

    // 当前地图模式：'start' 或 'end'
    var currentMapMode = 'start';

    // 存储行政区划数据
    var provinceData = [];
    var cityData = {};
    var districtData = {};

    // 设置地图模式
    function setMapMode(mode) {
        console.log('🗺️ 切换地图模式:', mode);
        currentMapMode = mode;

        // 更新按钮状态
        $('#btnModeStart').removeClass('active');
        $('#btnModeEnd').removeClass('active');

        if (mode === 'start') {
            $('#btnModeStart').addClass('active');
            console.log('✅ 当前模式：设置出发地');
        } else {
            $('#btnModeEnd').addClass('active');
            console.log('✅ 当前模式：设置目的地');
        }
    }

    // 初始化主地图
    function initMainMap() {
        console.log('🗺️ 开始初始化主地图...');

        // 检查 AMap 对象是否存在
        if (typeof AMap === 'undefined') {
            console.error('❌ AMap 对象未加载，请检查网络或 API key');
            alert('地图服务加载失败，请刷新页面重试');
            return;
        }

        console.log('✅ AMap 对象已加载，版本:', AMap.version);

        try {
            // 创建地图实例
            var centerLngLat = new AMap.LngLat(116.397428, 39.90923);
            mainMap = new AMap.Map('mainMapContainer', {
                zoom: 15,
                center: centerLngLat,
                viewMode: '2D'
                // 不设置 mapStyle，使用高德默认鲜艳色调
            });

            console.log('✅ 主地图创建成功');

            // 绑定地图点击事件
            mainMap.on('click', function(e) {
                var lnglat = e.lnglat;
                console.log('🎯 地图被点击，经纬度:', lnglat);
                console.log('🎯 当前地图模式:', currentMapMode);
                get_address_by_lnglat_for_main_map(lnglat, currentMapMode);
            });

            console.log('🎯 地图点击事件已绑定');

            // 自动获取当前位置并填充到出发地
            setTimeout(function() {
                autoLoadCurrentLocationToStart();
            }, 1000);
            
            // 初始化 WebSocket 接收实时位置
            initLocationWebSocket();

        } catch (error) {
            console.error('❌ 地图创建失败:', error);
            alert('地图初始化失败：' + error.message);
        }
    }

    // 初始化定位服务和行政区划数据
    function initGeolocationAndDistrict() {
        // 定位实例
        geolocation = new AMap.Geolocation({
            enableHighAccuracy: true,  // 高精度定位
            timeout: 10000,
            buttonPosition: 'RB',
            buttonOffset: new AMap.Pixel(10, 20),
            zoomToAccuracy: true
        });

        console.log('📍 定位服务初始化成功');

        // 初始化行政区划查询
        districtSearch = new AMap.DistrictSearch({
            level: 'country',     // 查询级别：国家（获取全国所有数据）
            subdistrict: 3,       // 返回下三级行政区（省→市→区县）
            extensions: 'all'     // 返回详细信息
        });

        // 查询中国所有省市区数据
        console.log('🚀 开始加载全国省市区数据...');
        districtSearch.search('中国', function(status, result) {
            if (status === 'complete') {
                console.log('✅ 全国数据加载成功');
                var provinces = result.districtList[0].districtList;
                console.log('📦 省份数量:', provinces.length);

                provinceData = provinces;

                // 填充省份下拉框
                fillProvinceSelect(provinces);
                console.log('✅ 省份下拉框已填充');

                // 存储每个省份的城市和区县数据（一次性加载所有数据）
                var totalCities = 0;
                var totalDistricts = 0;
                var citiesWithDistricts = 0;

                provinces.forEach(function(province) {
                    if (province.districtList && province.districtList.length > 0) {
                        cityData[province.adcode] = province.districtList;
                        totalCities += province.districtList.length;

                        // 同时缓存所有区县数据
                        province.districtList.forEach(function(city) {
                            if (city.districtList && city.districtList.length > 0) {
                                districtData[city.adcode] = city.districtList;
                                totalDistricts += city.districtList.length;
                                citiesWithDistricts++;
                            }
                        });
                    } else {
                        cityData[province.adcode] = [];
                    }
                });

                console.log('✅ 所有数据已缓存到内存');
                console.log('📊 缓存统计：');
                console.log('   - 省份：', provinces.length, '个');
                console.log('   - 城市：', totalCities, '个');
                console.log('   - 有区县数据的城市：', citiesWithDistricts, '个');
                console.log('   - 区县总数：', totalDistricts, '个');
                console.log('📊 cityData 键数量:', Object.keys(cityData).length);
                console.log('📊 districtData 键数量:', Object.keys(districtData).length);

                // 标记省份数据已就绪
                window.provinceDataReady = true;
            } else {
                console.error('❌ 全国数据加载失败:', status);
                console.error('错误详情:', result);
            }
        });

        // 异步加载 Geocoder 插件并初始化
        AMap.plugin('AMap.Geocoder', function() {
            geocoder = new AMap.Geocoder({
                city: '全国'  // 支持传入城市名、adcode 和 citycode
            });

            console.log('✅ 逆地理编码插件加载成功');

            // 初始化省市区联动选择
            initAddressSelectors();

            // 绑定目的地址输入框的地理编码
            $('#endAddress').on('blur', function() {
                var endAddress = $(this).val();
                if (endAddress && endAddress.trim()) {
                    console.log('🗺️ 开始对目的地址进行地理编码:', endAddress);
                    geocoder.getLocation(endAddress, function(status, result) {
                        console.log('目的地址地理编码返回 - status:', status);
                        console.log('目的地址地理编码返回 - result:', result);

                        if (status === 'complete' && result.info === 'OK') {
                            var geocode = result.geocodes[0];
                            if (geocode && geocode.location) {
                                var lng = geocode.location.lng;
                                var lat = geocode.location.lat;
                                $('#endLngLat').val(lng + ',' + lat);
                                console.log('✅ 目的地址地理编码成功，经纬度:', lng, lat);

                                // 计算距离
                                calculateDistance();
                            }
                        } else {
                            console.error('❌ 目的地址地理编码失败:', status, result);
                            alert('无法获取目的地的精确位置，请检查地址是否正确');
                        }
                    });
                }
            });

            // 同样为出发地址添加地理编码（支持手动输入）
            $('#startAddress').on('blur', function() {
                var startAddress = $(this).val();
                if (startAddress && startAddress.trim()) {
                    console.log('🗺️ 开始对出发地址进行地理编码:', startAddress);
                    geocoder.getLocation(startAddress, function(status, result) {
                        console.log('出发地址地理编码返回 - status:', status);
                        console.log('出发地址地理编码返回 - result:', result);

                        if (status === 'complete' && result.info === 'OK') {
                            var geocode = result.geocodes[0];
                            if (geocode && geocode.location) {
                                var lng = geocode.location.lng;
                                var lat = geocode.location.lat;
                                $('#startLngLat').val(lng + ',' + lat);
                                console.log('✅ 出发地址地理编码成功，经纬度:', lng, lat);

                                // 计算距离
                                calculateDistance();
                            }
                        } else {
                            console.error('❌ 出发地址地理编码失败:', status, result);
                        }
                    });
                }
            });
        });

        // 初始化地址联想功能
        initAutocomplete();
    }

    // 初始化地址联想功能 - 实时自动搜索 + 智能更新省市区
    function initAutocomplete() {
        console.log('🔍 开始初始化地址搜索（实时模式）...');

        var startTimer = null;
        var endTimer = null;

        // 出发地地址输入框 - 实时搜索 + 智能更新省市区
        $('#startDetail').on('input', function() {
            var keyword = $(this).val().trim();

            // 清除之前的定时器
            if (startTimer) {
                clearTimeout(startTimer);
            }

            // 少于 2 个字符不搜索
            if (keyword.length < 2) {
                $('#startSuggestionPanel').hide().empty();
                return;
            }

            // 防抖：停止输入 300ms 后再搜索
            startTimer = setTimeout(function() {
                console.log('🔍 出发地实时搜索:', keyword);
                searchStartAddressRealtime(keyword);
            }, 300);
        });

        // 目的地地址输入框 - 实时搜索 + 智能更新省市区
        $('#endDetail').on('input', function() {
            var keyword = $(this).val().trim();

            // 清除之前的定时器
            if (endTimer) {
                clearTimeout(endTimer);
            }

            // 少于 2 个字符不搜索
            if (keyword.length < 2) {
                $('#endSuggestionPanel').hide().empty();
                return;
            }

            // 防抖：停止输入 300ms 后再搜索
            endTimer = setTimeout(function() {
                console.log('🔍 目的地实时搜索:', keyword);
                searchEndAddressRealtime(keyword);
            }, 300);
        });

        // 点击其他地方关闭建议面板
        $(document).on('click', function(e) {
            if (!$(e.target).closest('#startDetail, #startSuggestionPanel').length) {
                $('#startSuggestionPanel').hide().empty();
            }
            if (!$(e.target).closest('#endDetail, #endSuggestionPanel').length) {
                $('#endSuggestionPanel').hide().empty();
            }
        });

        console.log('🎉 地址联想功能已启用！输入时自动显示建议');
    }

    // 实时搜索出发地地址
    function searchStartAddressRealtime(keyword) {
        if (!keyword || keyword.length < 2) {
            $('#startSuggestionPanel').hide().empty();
            return;
        }

        var startPlaceSearch = new AMap.PlaceSearch({
            pageSize: 8,
            pageIndex: 1,
            city: '全国',
            extensions: 'base'
        });

        startPlaceSearch.search(keyword, function(status, result) {
            if (status === 'complete' && result.poiList && result.poiList.count > 0) {
                var pois = result.poiList.pois;
                console.log('✅ 出发地找到', pois.length, '条建议');
                displaySuggestions(pois, 'start');
            } else {
                $('#startSuggestionPanel').hide().empty();
            }
        });
    }

    // 实时搜索目的地地址
    function searchEndAddressRealtime(keyword) {
        if (!keyword || keyword.length < 2) {
            $('#endSuggestionPanel').hide().empty();
            return;
        }

        var endPlaceSearch = new AMap.PlaceSearch({
            pageSize: 8,
            pageIndex: 1,
            city: '全国',
            extensions: 'base'
        });

        endPlaceSearch.search(keyword, function(status, result) {
            if (status === 'complete' && result.poiList && result.poiList.count > 0) {
                var pois = result.poiList.pois;
                console.log('✅ 目的地找到', pois.length, '条建议');
                displaySuggestions(pois, 'end');
            } else {
                $('#endSuggestionPanel').hide().empty();
            }
        });
    }

    // 搜索出发地地址
    function searchStartAddress() {
        var keyword = $('#startDetail').val().trim();
        if (keyword.length < 2) {
            alert('请输入至少 2 个字符的地址');
            return;
        }

        console.log('🔍 搜索出发地关键词:', keyword);

        var startPlaceSearch = new AMap.PlaceSearch({
            pageSize: 8,
            pageIndex: 1,
            city: '全国',
            extensions: 'base'
        });

        startPlaceSearch.search(keyword, function(status, result) {
            if (status === 'complete' && result.poiList && result.poiList.count > 0) {
                var pois = result.poiList.pois;
                console.log('✅ 找到', pois.length, '条建议');
                displaySuggestions(pois, 'start');
            } else {
                $('#startSuggestionPanel').hide().empty();
                alert('未找到相关地址，请尝试其他关键词');
            }
        });
    }

    // 搜索目的地地址
    function searchEndAddress() {
        var keyword = $('#endDetail').val().trim();
        if (keyword.length < 2) {
            alert('请输入至少 2 个字符的地址');
            return;
        }

        console.log('🔍 搜索目的地关键词:', keyword);

        var endPlaceSearch = new AMap.PlaceSearch({
            pageSize: 8,
            pageIndex: 1,
            city: '全国',
            extensions: 'base'
        });

        endPlaceSearch.search(keyword, function(status, result) {
            if (status === 'complete' && result.poiList && result.poiList.count > 0) {
                var pois = result.poiList.pois;
                console.log('✅ 找到', pois.length, '条建议');
                displaySuggestions(pois, 'end');
            } else {
                $('#endSuggestionPanel').hide().empty();
                alert('未找到相关地址，请尝试其他关键词');
            }
        });
    }

    // 支持回车键触发搜索
    $('#startDetail').on('keypress', function(e) {
        if (e.which === 13) {
            searchStartAddress();
        }
    });

    $('#endDetail').on('keypress', function(e) {
        if (e.which === 13) {
            searchEndAddress();
        }
    });

    // 显示建议列表
    function displaySuggestions(pois, prefix) {
        var $panel = $('#' + prefix + 'SuggestionPanel');
        $panel.empty();

        pois.forEach(function(poi) {
            var $item = $('<div class="amap-suggestion-item"></div>');

            // 地点名称（带高亮）
            var $name = $('<div class="suggestion-name"></div>');
            $name.html('<span class="suggestion-location-icon"></span>' + poi.name);

            // 地址信息
            if (poi.address) {
                var $address = $('<div class="suggestion-address">' + poi.address + '</div>');
                $item.append($address);
            }

            // 区域和类型
            if (poi.district || poi.type) {
                var $meta = $('<div></div>');
                if (poi.district) {
                    $meta.append('<span class="suggestion-district">' + poi.district + '</span>');
                }
                if (poi.type) {
                    $meta.append('<span class="suggestion-type">' + poi.type + '</span>');
                }
                $item.prepend($meta);
            }

            $item.prepend($name);

            // 点击选择 POI
            $item.on('click', function() {
                console.log('📍 用户选择了:', poi);
                console.log('🔍 POI 完整数据:', poi);
                console.log('🔍 POI 所有属性:', Object.keys(poi));
                console.log('🔍 adcode:', poi.adcode);
                console.log('🔍 cityname:', poi.cityname);
                console.log('🔍 city:', poi.city);
                console.log('🔍 district:', poi.district);
                console.log('🔍 adname:', poi.adname);
                console.log('🔍 address:', poi.address);

                var address = poi.address || '';
                var location = poi.location;

                console.log('📍 准备使用经纬度进行逆地理编码:', location);

                // 使用经纬度进行逆地理编码获取完整的省市区信息
                if (location) {
                    geocoder.getAddress(location, function(status, result) {
                        console.log('🔍 逆地理编码状态:', status);
                        console.log('🔍 逆地理编码结果:', result);

                        if (status === 'complete' && result.info === 'OK') {
                            var addressComponent = result.regeocode.addressComponent;
                            var formattedAddress = result.regeocode.formattedAddress;

                            console.log('✅ 逆地理编码成功 - 地址组件:', addressComponent);
                            console.log('✅ 格式化地址:', formattedAddress);

                            // 直接使用 parseAddressToDropdowns 处理
                            parseAddressToDropdowns(addressComponent, formattedAddress, prefix);

                            // 填充隐藏字段
                            $('#' + prefix + 'LngLat').val(location.lng + ',' + location.lat);

                            $panel.hide().empty();
                        } else {
                            console.error('❌ 逆地理编码失败:', result);
                            // 失败时使用备用方案：从地址文本中提取
                            handlePOIWithoutGeocode(poi, prefix);
                        }
                    });
                } else {
                    console.error('❌ POI 没有位置信息');
                    handlePOIWithoutGeocode(poi, prefix);
                }
            });

            $panel.append($item);
        });

        $panel.show();
    }

    // 处理 POI 选择但逆地理编码失败的情况（备用方案）
    function handlePOIWithoutGeocode(poi, prefix) {
        console.log('⚠️ 使用备用方案处理 POI:', poi);

        var address = poi.address || '';
        var location = poi.location;

        // 尝试从地址中提取省市区
        var province = '';
        var city = '';
        var district = '';

        if (address) {
            // 尝试匹配省份
            if (window.provinceData && window.provinceData.length > 0) {
                for (var i = 0; i < window.provinceData.length; i++) {
                    if (address.indexOf(provinceData[i].name) !== -1) {
                        province = provinceData[i].name;
                        console.log('💡 从地址提取省份:', province);
                        break;
                    }
                }
            }

            // 尝试匹配城市（简单匹配常见城市后缀）
            var cityMatch = address.match(/([\u4e00-\u9fa5]+[市州县])/);
            if (cityMatch) {
                city = cityMatch[1];
                console.log('💡 从地址提取城市:', city);
            }
        }

        // 使用 selectAddress 处理
        selectAddress({
            province: province,
            city: city,
            district: district,
            address: address,
            location: location
        }, prefix);

        // 填充隐藏字段
        if (location) {
            $('#' + prefix + 'LngLat').val(location.lng + ',' + location.lat);
        }
    }

    // 根据 adcode 获取省份名称（简化版）
    function getProvinceName(adcode) {
        // 这里可以根据 adcode 前两位映射省份
        // 简化处理，返回空字符串
        return '';
    }

    // 处理地址选择 - 优化省市区联动
    function selectAddress(data, prefix) {
        console.log('📝 处理地址选择:', data, prefix);

        var province = data.province || '';
        var city = data.city || '';
        var district = data.district || '';
        var address = data.address || '';
        var location = data.location; // {lng: xxx, lat: xxx}

        console.log('📍 解析结果:', {province, city, district, address});
        console.log('🔍 省份数据:', province, '城市数据:', city, '区县数据:', district);

        // 检查下拉框中是否有选项
        var $province = $('#' + prefix + 'Province');
        console.log('📋 省份下拉框选项数量:', $province.find('option').length);
        console.log('📋 省份下拉框所有选项:', $province.html());

        // 1. 先选择省份
        if (province) {
            var optionFound = false;
            $province.find('option').each(function() {
                var optionText = $(this).text();
                var optionDataName = $(this).data('name');
                console.log('🔍 检查选项:', {text: optionText, 'data-name': optionDataName});

                if (optionDataName === province || optionText === province ||
                    optionText.indexOf(province) !== -1 || optionDataName === province) {
                    $province.val($(this).val());
                    optionFound = true;
                    console.log('✅ 找到匹配的省份:', optionText);
                    return false;
                }
            });

            if (optionFound) {
                console.log('✅ 省份已选:', province);
                // 触发 change 事件，加载城市数据
                $province.trigger('change');

                // 2. 等待城市数据加载后选择城市
                setTimeout(function() {
                    if (city) {
                        var $city = $('#' + prefix + 'City');
                        var cityOptionFound = false;
                        $city.find('option').each(function() {
                            if ($(this).data('name') === city || $(this).text() === city) {
                                $city.val($(this).val());
                                cityOptionFound = true;
                                return false;
                            }
                        });

                        if (cityOptionFound) {
                            console.log('✅ 城市已选:', city);
                            // 触发 change 事件，加载区县数据
                            $city.trigger('change');

                            // 3. 等待区县数据加载后选择区县
                            setTimeout(function() {
                                if (district) {
                                    var $district = $('#' + prefix + 'District');
                                    var districtOptionFound = false;
                                    $district.find('option').each(function() {
                                        if ($(this).data('name') === district || $(this).text() === district) {
                                            $district.val($(this).val());
                                            districtOptionFound = true;
                                            return false;
                                        }
                                    });

                                    if (districtOptionFound) {
                                        console.log('✅ 区县已选:', district);
                                    } else {
                                        console.log('⚠️ 未找到匹配的区县:', district);
                                    }
                                }

                                // 4. 填充详细地址并更新隐藏字段
                                finishAddressSelection(address, prefix, location, province, city, district);

                            }, 300); // 等待区县数据加载
                        } else {
                            console.log('⚠️ 未找到匹配的城市:', city);
                            finishAddressSelection(address, prefix, location, province, city, district);
                        }
                    } else {
                        finishAddressSelection(address, prefix, location, province, city, district);
                    }
                }, 300); // 等待城市数据加载
            } else {
                console.log('⚠️ 未找到匹配的省份:', province);
                console.log('💡 尝试直接设置省份值为:', province);
                $province.val(province);
                $province.trigger('change');
                finishAddressSelection(address, prefix, location, province, city, district);
            }
        } else {
            finishAddressSelection(address, prefix, location, province, city, district);
        }
    }

    // 完成地址选择的后续处理
    function finishAddressSelection(address, prefix, location, province, city, district) {
        // 填充详细地址
        $('#' + prefix + 'Detail').val(address);
        console.log('✅ 详细地址已填:', address);

        // 更新隐藏字段
        var fullAddress = (province || '') + (city || '') + (district || '') + address;
        $('#' + prefix + 'Address').val(fullAddress);

        // 设置经纬度
        if (location) {
            var lnglat = location.lng + ',' + location.lat;
            $('#' + prefix + 'LngLat').val(lnglat);
            console.log('✅ 经纬度已设:', lnglat);
            calculateDistance();
        } else {
            // 地理编码获取经纬度
            geocoder.getLocation(fullAddress, function(status, result) {
                if (status === 'complete' && result.info === 'OK') {
                    var geocode = result.geocodes[0];
                    if (geocode && geocode.location) {
                        var lng = geocode.location.lng;
                        var lat = geocode.location.lat;
                        $('#' + prefix + 'LngLat').val(lng + ',' + lat);
                        console.log('✅ 地理编码成功');
                        calculateDistance();
                    }
                }
            });
        }
    }

    // 填充省份下拉框
    function fillProvinceSelect(provinces) {
        var $startProvince = $('#startProvince');
        var $endProvince = $('#endProvince');

        provinces.forEach(function(province) {
            var option = '<option value="' + province.adcode + '" data-name="' + province.name + '">' + province.name + '</option>';
            $startProvince.append(option);
            $endProvince.append(option);
        });
    }

    // 初始化省市区联动选择
    function initAddressSelectors() {
        // 出发地 - 省份变化
        $('#startProvince').on('change', function() {
            var adcode = $(this).val();
            var provinceName = $(this).find('option:selected').data('name');
            console.log('📍 省份改变:', {adcode, provinceName});
            loadCityData(adcode, provinceName, 'start');
        });

        // 出发地 - 城市变化
        $('#startCity').on('change', function() {
            var adcode = $(this).val();
            var cityName = $(this).find('option:selected').data('name');
            console.log('📍 城市改变:', {adcode, cityName});
            loadDistrictData(adcode, cityName, 'start');
        });

        // 出发地 - 区县变化
        $('#startDistrict').on('change', function() {
            console.log('📍 区县改变:', $(this).val());
            updateStartAddress();
        });

        // 出发地详细地址变化
        $('#startDetail').on('input change', function() {
            updateStartAddress();
        });

        // 目的地 - 省份变化
        $('#endProvince').on('change', function() {
            var adcode = $(this).val();
            var provinceName = $(this).find('option:selected').data('name');
            console.log('📍 目的地省份改变:', {adcode, provinceName});
            loadCityData(adcode, provinceName, 'end');
        });

        // 目的地 - 城市变化
        $('#endCity').on('change', function() {
            var adcode = $(this).val();
            var cityName = $(this).find('option:selected').data('name');
            console.log('📍 目的地城市改变:', {adcode, cityName});
            loadDistrictData(adcode, cityName, 'end');
        });

        // 目的地 - 区县变化
        $('#endDistrict').on('change', function() {
            console.log('📍 目的地区县改变:', $(this).val());
            updateEndAddress();
        });

        // 目的地详细地址变化
        $('#endDetail').on('input change', function() {
            updateEndAddress();
        });
    }

    // 加载城市数据
    function loadCityData(provinceAdcode, provinceName, prefix) {
        var $city = $('#' + prefix + 'City');
        var $district = $('#' + prefix + 'District');

        console.log('🏙️ loadCityData 被调用:', {provinceAdcode, provinceName, prefix});
        console.log('📦 cityData 中的数据:', cityData[provinceAdcode]);

        // 清空城市和区县
        $city.html('<option value="">城市</option>');
        $district.html('<option value="">区县</option>');

        if (!provinceAdcode) {
            console.warn('⚠️ 省份 adcode 为空');
            return;
        }

        var cities = cityData[provinceAdcode];
        console.log('📋 获取到城市数据:', cities);

        if (cities && cities.length > 0) {
            console.log('✅ 开始填充城市下拉框，城市数量:', cities.length);
            cities.forEach(function(city) {
                var option = '<option value="' + city.adcode + '" data-name="' + city.name + '">' + city.name + '</option>';
                $city.append(option);
            });
            console.log('✅ 城市下拉框填充完成');
        } else {
            console.warn('⚠️ 未找到省份的城市数据:', provinceName, 'adcode:', provinceAdcode);
            console.log('🔍 cityData 的所有键:', Object.keys(cityData));
        }
    }

    // 加载区县数据 - 直接从缓存读取
    function loadDistrictData(cityAdcode, cityName, prefix) {
        var $district = $('#' + prefix + 'District');

        console.log('🏘️ 加载区县数据:', {cityAdcode, cityName, prefix});

        // 清空区县
        $district.html('<option value="">区县</option>');

        if (!cityAdcode) {
            console.warn('⚠️ 城市 adcode 为空');
            return;
        }

        // 直接从缓存读取
        var districts = districtData[cityAdcode];

        if (districts && districts.length > 0) {
            console.log('✅ 从缓存读取到', districts.length, '个区县');
            districts.forEach(function(district) {
                var option = '<option value="' + district.adcode + '" data-name="' + district.name + '">' + district.name + '</option>';
                $district.append(option);
            });
            console.log('✅ 区县下拉框填充完成');
        } else {
            console.warn('⚠️ 该城市没有区县数据:', cityName);
            // 特殊处理：某些城市（如东莞市、中山市）是直筒子市，没有区县
            // 这种情况下，直接把城市作为区县
            var option = '<option value="' + cityAdcode + '" data-name="' + cityName + '">' + cityName + '</option>';
            $district.append(option);
            console.log('ℹ️ 已添加城市选项作为区县（直筒子市）');
        }
    }

    // 更新出发地址 - 自动调用地理编码 API 获取经纬度
    function updateStartAddress() {
        var province = $('#startProvince').find('option:selected').data('name') || '';
        var city = $('#startCity').find('option:selected').data('name') || '';
        var district = $('#startDistrict').find('option:selected').data('name') || '';
        var detail = $('#startDetail').val().trim();
        var adcode = $('#startDistrict').val() || $('#startCity').val() || $('#startProvince').val();

        var fullAddress = province + city + district + detail;
        $('#startAddress').val(fullAddress);
        $('#startAdcode').val(adcode);

        console.log('📝 出发地址已更新 (本地):', fullAddress);

        // 如果详细地址包含省市区信息，自动更新下拉框
        if (detail && detail.length >= 4) {
            updateProvinceCityDistrictFromDetail(detail, 'start');
        }

        // 自动调用地理编码 API 获取经纬度（只有当省市区都已选择时才调用）
        if (geocoder && fullAddress && province && city) {
            console.log('🗺️ 开始对出发地址进行地理编码:', fullAddress);
            geocoder.getLocation(fullAddress, function(status, result) {
                if (status === 'complete' && result.info === 'OK') {
                    var geocode = result.geocodes[0];
                    if (geocode && geocode.location) {
                        var lng = geocode.location.lng;
                        var lat = geocode.location.lat;
                        $('#startLngLat').val(lng + ',' + lat);
                        console.log('✅ 出发地址地理编码成功:', lng, lat);
                        // 触发距离计算
                        calculateDistance();
                    }
                } else {
                    console.error('❌ 出发地址地理编码失败 - status:', status);
                    // 不弹窗提示，避免打扰用户
                }
            });
        } else {
            console.log('⚠️ 省市区未完全选择，暂不进行地理编码');
        }
    }

    // 搜索出发地址 - 用户点击确认按钮时调用地理编码 API
    function searchStartAddress() {
        var province = $('#startProvince').find('option:selected').data('name') || '';
        var city = $('#startCity').find('option:selected').data('name') || '';
        var district = $('#startDistrict').find('option:selected').data('name') || '';
        var detail = $('#startDetail').val().trim();

        if (!province || !city) {
            alert('请先选择省份和城市');
            return;
        }

        var fullAddress = province + city + district + detail;
        console.log('🔍 开始搜索出发地址:', fullAddress);

        // 调用高德地理编码 API
        geocoder.getLocation(fullAddress, function(status, result) {
            if (status === 'complete' && result.info === 'OK') {
                var geocode = result.geocodes[0];
                if (geocode && geocode.location) {
                    var lng = geocode.location.lng;
                    var lat = geocode.location.lat;
                    $('#startLngLat').val(lng + ',' + lat);
                    console.log('✅ 出发地址地理编码成功:', lng, lat);
                    calculateDistance();
                } else {
                    alert('未找到该地址的经纬度信息，请检查地址是否正确');
                }
            } else {
                console.error('❌ 地理编码失败 - status:', status);
                alert('地址查询失败，请稍后重试');
            }
        });
    }

    // 更新目的地址 - 自动调用地理编码 API 获取经纬度
    function updateEndAddress() {
        var province = $('#endProvince').find('option:selected').data('name') || '';
        var city = $('#endCity').find('option:selected').data('name') || '';
        var district = $('#endDistrict').find('option:selected').data('name') || '';
        var detail = $('#endDetail').val().trim();
        var adcode = $('#endDistrict').val() || $('#endCity').val() || $('#endProvince').val();

        var fullAddress = province + city + district + detail;
        $('#endAddress').val(fullAddress);
        $('#endAdcode').val(adcode);

        console.log('📝 目的地址已更新 (本地):', fullAddress);

        // 如果详细地址包含省市区信息，自动更新下拉框
        if (detail && detail.length >= 4) {
            updateProvinceCityDistrictFromDetail(detail, 'end');
        }

        // 自动调用地理编码 API 获取经纬度（只有当省市区都已选择时才调用）
        if (geocoder && fullAddress && province && city) {
            console.log('🗺️ 开始对目的地址进行地理编码:', fullAddress);
            geocoder.getLocation(fullAddress, function(status, result) {
                if (status === 'complete' && result.info === 'OK') {
                    var geocode = result.geocodes[0];
                    if (geocode && geocode.location) {
                        var lng = geocode.location.lng;
                        var lat = geocode.location.lat;
                        $('#endLngLat').val(lng + ',' + lat);
                        console.log('✅ 目的地址地理编码成功:', lng, lat);
                        // 触发距离计算
                        calculateDistance();
                    }
                } else {
                    console.error('❌ 目的地址地理编码失败 - status:', status);
                    // 不弹窗提示，避免打扰用户
                }
            });
        } else {
            console.log('⚠️ 省市区未完全选择，暂不进行地理编码');
        }
    }

    // 搜索目的地址 - 用户点击确认按钮时调用地理编码 API
    function searchEndAddress() {
        var province = $('#endProvince').find('option:selected').data('name') || '';
        var city = $('#endCity').find('option:selected').data('name') || '';
        var district = $('#endDistrict').find('option:selected').data('name') || '';
        var detail = $('#endDetail').val().trim();

        if (!province || !city) {
            alert('请先选择省份和城市');
            return;
        }

        var fullAddress = province + city + district + detail;
        console.log('🔍 开始搜索目的地址:', fullAddress);

        // 调用高德地理编码 API
        geocoder.getLocation(fullAddress, function(status, result) {
            if (status === 'complete' && result.info === 'OK') {
                var geocode = result.geocodes[0];
                if (geocode && geocode.location) {
                    var lng = geocode.location.lng;
                    var lat = geocode.location.lat;
                    $('#endLngLat').val(lng + ',' + lat);
                    console.log('✅ 目的地址地理编码成功:', lng, lat);
                    calculateDistance();
                } else {
                    alert('未找到该地址的经纬度信息，请检查地址是否正确');
                }
            } else {
                console.error('❌ 地理编码失败 - status:', status);
                alert('地址查询失败，请稍后重试');
            }
        });
    }

    // 获取当前位置 - 已废弃，请使用 getInputLocation
    var isAutoLocation = true; // 标记是否为自动定位

    function getCurrentLocation() {
        console.log('⚠️ getCurrentLocation 已废弃，请使用 getInputLocation');
        // 此函数已不再使用，保留以避免引用错误
    }

    // 根据经纬度获取地址（v2.0 官方方式）- 已废弃
    function get_address_by_lnglat(lnglat) {
        console.log('⚠️ get_address_by_lnglat 已废弃，请使用 get_address_by_lnglat_for_main_map');
    }

    // 为输入框获取当前位置
    function getInputLocation(prefix) {
        console.log('📍 正在获取当前位置用于', prefix, '输入框...');

        var $btn = $('#' + prefix + 'Detail').siblings('.location-input-btn');
        $btn.html('<i class="fa fa-spinner fa-spin"></i> 定位中...');

        if (!geolocation) {
            alert('定位服务未初始化，请稍后重试');
            $btn.html('<i class="fa fa-crosshairs"></i> 当前位置');
            return;
        }

        geolocation.getCurrentPosition(function(status, result) {
            console.log('🔍 定位回调 - status:', status);
            console.log('🔍 定位回调 - result.info:', result && result.info);
            console.log('🔍 定位回调 - result.position:', result && result.position);

            // 修正判断条件：status 是数字 0 表示成功，info 是 'SUCCESS'
            if ((status === 0 || status === 'complete') && (result.info === 'SUCCESS' || result.info === 'OK')) {
                console.log('✅ 高德定位成功:', result);

                var lnglat = new AMap.LngLat(result.position.lng, result.position.lat);

                // 获取地址并填充
                get_address_by_lnglat_for_input(lnglat, prefix);

                // 移动主地图中心点到当前位置
                if (mainMap) {
                    mainMap.setCenter(lnglat);
                    mainMap.setZoom(16);
                }

                $btn.html('<i class="fa fa-check"></i> 定位成功');
                setTimeout(function() {
                    $btn.html('<i class="fa fa-crosshairs"></i> 当前位置');
                }, 2000);
            } else {
                console.error('❌ 高德定位失败 - status:', status);
                console.error('错误详情:', result);

                var errorMsg = result && result.message ? result.message : '定位失败';
                alert('定位失败：' + errorMsg + '\n\n💡 请在地图上手动点击选择位置');
                $btn.html('<i class="fa fa-crosshairs"></i> 当前位置');
            }
        });
    }

    // 根据经纬度获取地址（用于输入框）
    function get_address_by_lnglat_for_input(lnglat, prefix) {
        console.log('🔍 get_address_by_lnglat_for_input 被调用，参数:', lnglat, 'prefix:', prefix);

        if (!geocoder) {
            console.error('❌ geocoder 对象未初始化');
            alert('逆地理编码服务未初始化，请稍后重试');
            return;
        }

        // 使用 v2.0 官方推荐的方式调用 getAddress
        geocoder.getAddress(lnglat, function(status, result) {
            console.log('逆地理编码返回 - status:', status);
            console.log('逆地理编码返回 - result:', result);

            // v2.0 判断条件
            if (status === 'complete' && result.info === 'OK') {
                var address = result.regeocode.formattedAddress;
                console.log('✅ 完整地址:', address);

                // 尝试提取更详细的道路信息
                var detailedAddress = extractDetailedAddress(result.regeocode, address);
                console.log('✅ 详细道路地址:', detailedAddress);

                // 解析省市区信息并填充下拉框
                parseAddressToDropdowns(result.regeocode.addressComponent, detailedAddress, prefix);

                // 保存经纬度到隐藏字段
                if (prefix === 'start') {
                    $('#startLngLat').val(lnglat.lng + ',' + lnglat.lat);
                    console.log('✅ 出发地经纬度已保存:', lnglat.lng + ',' + lnglat.lat);

                    // 添加或更新出发地标记
                    if (startMarker) {
                        mainMap.remove(startMarker);
                    }
                    startMarker = new AMap.Marker({
                        position: lnglat,
                        map: mainMap,
                        draggable: false,
                        title: '出发地',
                        extData: {
                            type: 'start'
                        }
                    });

                    // 使用绿色定位标点
                    var startContent = createGreenMarkerContent();
                    startMarker.setContent(startContent);
                } else {
                    $('#endLngLat').val(lnglat.lng + ',' + lnglat.lat);
                    console.log('✅ 目的地经纬度已保存:', lnglat.lng + ',' + lnglat.lat);

                    // 添加或更新目的地标记
                    if (endMarker) {
                        mainMap.remove(endMarker);
                    }
                    endMarker = new AMap.Marker({
                        position: lnglat,
                        map: mainMap,
                        draggable: false,
                        title: '目的地',
                        extData: {
                            type: 'end'
                        }
                    });

                    // 使用红色定位标点
                    var endContent = createRedMarkerContent();
                    endMarker.setContent(endContent);
                }

                console.log('✅ 标记已添加到主地图');

                // 触发距离计算
                calculateDistance();
            } else {
                console.error('❌ 逆地理编码失败 - status:', status);
                console.error('❌ 逆地理编码失败 - result.info:', result.info);
                console.error('❌ 逆地理编码失败 - result.message:', result.message);

                alert('无法获取详细地址，错误代码：' + (result.info || status) + '\n错误信息：' + (result.message || '未知错误'));
            }
        });
    }

    // 根据经纬度获取地址（用于主地图）
    function get_address_by_lnglat_for_main_map(lnglat, prefix) {
        console.log('🔍 get_address_by_lnglat_for_main_map 被调用，参数:', lnglat, 'prefix:', prefix);

        if (!geocoder) {
            console.error('❌ geocoder 对象未初始化');
            alert('逆地理编码服务未初始化，请稍后重试');
            return;
        }

        // 使用 v2.0 官方推荐的方式调用 getAddress
        geocoder.getAddress(lnglat, function(status, result) {
            console.log('逆地理编码返回 - status:', status);
            console.log('逆地理编码返回 - result:', result);

            // v2.0 判断条件
            if (status === 'complete' && result.info === 'OK') {
                var address = result.regeocode.formattedAddress;
                console.log('✅ 完整地址:', address);

                // 尝试提取更详细的道路信息
                var detailedAddress = extractDetailedAddress(result.regeocode, address);
                console.log('✅ 详细道路地址:', detailedAddress);

                // 解析省市区信息并填充下拉框
                parseAddressToDropdowns(result.regeocode.addressComponent, detailedAddress, prefix);

                // 保存经纬度到隐藏字段
                if (prefix === 'start') {
                    $('#startLngLat').val(lnglat.lng + ',' + lnglat.lat);
                    console.log('✅ 出发地经纬度已保存:', lnglat.lng + ',' + lnglat.lat);

                    // 添加或更新出发地标记
                    if (startMarker) {
                        mainMap.remove(startMarker);
                    }
                    startMarker = new AMap.Marker({
                        position: lnglat,
                        map: mainMap,
                        draggable: false,
                        title: '出发地',
                        extData: {
                            type: 'start'
                        }
                    });

                    // 使用绿色定位标点
                    var startContent = createGreenMarkerContent();
                    startMarker.setContent(startContent);
                } else {
                    $('#endLngLat').val(lnglat.lng + ',' + lnglat.lat);
                    console.log('✅ 目的地经纬度已保存:', lnglat.lng + ',' + lnglat.lat);

                    // 添加或更新目的地标记
                    if (endMarker) {
                        mainMap.remove(endMarker);
                    }
                    endMarker = new AMap.Marker({
                        position: lnglat,
                        map: mainMap,
                        draggable: false,
                        title: '目的地',
                        extData: {
                            type: 'end'
                        }
                    });

                    // 使用红色定位标点
                    var endContent = createRedMarkerContent();
                    endMarker.setContent(endContent);
                }

                console.log('✅ 标记已添加到主地图');

                // 触发距离计算
                calculateDistance();
            } else {
                console.error('❌ 逆地理编码失败 - status:', status);
                console.error('❌ 逆地理编码失败 - result.info:', result.info);
                console.error('❌ 逆地理编码失败 - result.message:', result.message);

                alert('无法获取详细地址，错误代码：' + (result.info || status) + '\n错误信息：' + (result.message || '未知错误'));
            }
        });
    }

    // 自动加载当前位置到出发地（进入页面时调用）
    function autoLoadCurrentLocationToStart() {
        console.log('🚀 开始自动获取当前位置并填充到出发地...');

        if (!geolocation) {
            console.warn('⚠️ 定位服务未初始化，无法自动获取位置');
            return;
        }

        // 显示一个友好的提示信息（可选）
        console.log('📍 正在获取您的当前位置...');

        geolocation.getCurrentPosition(function(status, result) {
            console.log('🔍 自动定位回调 - status:', status);
            console.log('🔍 自动定位回调 - result.info:', result && result.info);

            // 判断定位是否成功
            if ((status === 0 || status === 'complete') && (result.info === 'SUCCESS' || result.info === 'OK')) {
                console.log('✅ 自动定位成功:', result);

                var lnglat = new AMap.LngLat(result.position.lng, result.position.lat);

                // 获取地址并填充到出发地
                get_address_by_lnglat_for_main_map(lnglat, 'start');

                // 移动主地图中心点到当前位置
                if (mainMap) {
                    mainMap.setCenter(lnglat);
                    mainMap.setZoom(16);
                }

                console.log('✅ 当前位置已自动填充到出发地');
            } else {
                console.warn('⚠️ 自动定位失败 - status:', status);
                console.warn('错误详情:', result);

                // 不弹窗提示，避免打扰用户
                console.log('💡 自动定位失败，用户可以手动选择出发地');
            }
        });
    }

    // 根据经纬度获取地址（用于地图选择器）- 已废弃，请使用 get_address_by_lnglat_for_main_map
    function get_address_by_lnglat_for_map_select(lnglat, prefix) {
        console.log('⚠️ get_address_by_lnglat_for_map_select 已废弃，请使用 get_address_by_lnglat_for_main_map');
        // 保留此函数以避免引用错误，但实际不再使用
    }

    // 解析地址组件到下拉框 - 优化版
    function parseAddressToDropdowns(addressComponent, detailedAddress, prefix) {
        if (!addressComponent) {
            console.warn('⚠️ 地址组件为空');
            return;
        }

        var province = addressComponent.province || '';
        var city = addressComponent.city || '';
        var district = addressComponent.district || '';
        var township = addressComponent.township || '';

        console.log('📍 parseAddressToDropdowns - 解析地址组件:', {province, city, district, township, prefix});
        console.log('📝 详细地址:', detailedAddress);

        // 确保省份数据已加载
        if (!window.provinceData || window.provinceData.length === 0) {
            console.warn('⚠️ 省份数据未加载，延迟处理');
            setTimeout(function() {
                parseAddressToDropdowns(addressComponent, detailedAddress, prefix);
            }, 200);
            return;
        }

        // 根据 prefix 选择对应的下拉框
        var $province = $('#' + prefix + 'Province');
        var $city = $('#' + prefix + 'City');
        var $district = $('#' + prefix + 'District');
        var $detail = $('#' + prefix + 'Detail');
        var $address = $('#' + prefix + 'Address');
        var $lnglat = $('#' + prefix + 'LngLat');

        console.log('🔍 检查下拉框状态:');
        console.log('   省份下拉框选项数:', $province.find('option').length);
        console.log('   要匹配的省份:', province);
        console.log('   要匹配的城市:', city);
        console.log('   要匹配的区县:', district);

        // 选择省份
        var provinceOption = $province.find('option[data-name="' + province + '"]');
        console.log('🔍 查找省份选项:', 'option[data-name="' + province + '"]', '找到:', provinceOption.length > 0);

        if (provinceOption.length === 0) {
            // 如果找不到，尝试从省份数据中查找
            for (var i = 0; i < window.provinceData.length; i++) {
                if (window.provinceData[i].name === province) {
                    provinceOption = $province.find('option[value="' + window.provinceData[i].adcode + '"]');
                    console.log('💡 从 provinceData 中找到省份:', province);
                    break;
                }
            }
        }

        if (provinceOption.length > 0) {
            $province.val(provinceOption.val());
            console.log('✅ 省份已选择:', province, 'value:', provinceOption.val());

            // 触发省份 change 事件以加载城市数据
            $province.trigger('change');

            // 延迟选择城市
            setTimeout(function() {
                // 选择城市
                console.log('🔍 城市下拉框选项数:', $city.find('option').length);
                var cityOption = $city.find('option[data-name="' + city + '"]');
                console.log('🔍 查找城市选项:', 'option[data-name="' + city + '"]', '找到:', cityOption.length > 0);

                if (cityOption.length > 0) {
                    $city.val(cityOption.val());
                    console.log('✅ 城市已选择:', city, 'value:', cityOption.val());

                    // 触发城市 change 事件以加载区县数据
                    $city.trigger('change');

                    // 延迟选择区县
                    setTimeout(function() {
                        // 选择区县
                        console.log('🔍 区县下拉框选项数:', $district.find('option').length);
                        var districtOption = $district.find('option[data-name="' + district + '"]');
                        console.log('🔍 查找区县选项:', 'option[data-name="' + district + '"]', '找到:', districtOption.length > 0);

                        if (districtOption.length > 0) {
                            $district.val(districtOption.val());
                            console.log('✅ 区县已选择:', district, 'value:', districtOption.val());
                        } else {
                            console.warn('⚠️ 未找到匹配的区县:', district);
                        }

                        // 填充详细地址（街道乡镇）
                        // 从详细地址中去除省市区部分
                        var detailPart = detailedAddress.replace(province, '').replace(city, '').replace(district, '');
                        if (township && detailPart.indexOf(township) === -1) {
                            $detail.val(township + detailPart);
                        } else {
                            $detail.val(detailPart);
                        }

                        console.log('✅ 详细地址已填充:', $detail.val());

                        // 手动更新隐藏字段，但不触发地理编码（因为已经有经纬度了）
                        var fullAddress = province + city + district + $detail.val();
                        $address.val(fullAddress);
                        console.log('✅ 隐藏地址字段已更新:', fullAddress);

                        // 触发价格计算
                        calculateDistance();
                    }, 200);
                } else {
                    console.warn('⚠️ 未找到匹配的城市选项:', city);
                    // 即使没有找到城市，也继续填充详细地址
                    $detail.val(detailedAddress);
                    $address.val(province + detailedAddress);
                }
            }, 200);
        } else {
            console.warn('⚠️ 未找到匹配的省份选项:', province);
            console.log('💡 省份下拉框所有选项:', $province.find('option').map(function() {
                return $(this).data('name');
            }).get().join(', '));
            // 如果没找到省份，直接使用详细地址
            $detail.val(detailedAddress);
            $address.val(detailedAddress);
        }
    }

    // 根据详细地址文本自动更新省市区下拉框
    function updateProvinceCityDistrictFromDetail(detailText, prefix) {
        if (!detailText || detailText.length < 2) {
            return;
        }

        console.log('🔍 根据详细地址更新省市区:', detailText, prefix);

        var province = '';
        var city = '';
        var district = '';

        // 尝试从地址中提取省份
        if (window.provinceData && window.provinceData.length > 0) {
            for (var i = 0; i < window.provinceData.length; i++) {
                var provName = window.provinceData[i].name;
                if (detailText.indexOf(provName) !== -1) {
                    province = provName;
                    console.log('💡 从地址中提取到省份:', province);
                    break;
                }
            }
        }

        // 尝试从地址中提取城市（匹配 XX 市、XX 州、XX 县等）
        if (province && cityData) {
            var provinceCode = '';
            for (var i = 0; i < window.provinceData.length; i++) {
                if (window.provinceData[i].name === province) {
                    provinceCode = window.provinceData[i].adcode;
                    break;
                }
            }

            if (provinceCode && cityData[provinceCode]) {
                var cities = cityData[provinceCode];
                for (var i = 0; i < cities.length; i++) {
                    var cityName = cities[i].name;
                    if (detailText.indexOf(cityName) !== -1) {
                        city = cityName;
                        console.log('💡 从地址中提取到城市:', city);
                        break;
                    }
                }
            }
        }

        // 尝试从地址中提取区县
        if (city && districtData) {
            var cityCode = '';
            if (cityData[provinceCode]) {
                for (var i = 0; i < cityData[provinceCode].length; i++) {
                    if (cityData[provinceCode][i].name === city) {
                        cityCode = cityData[provinceCode][i].adcode;
                        break;
                    }
                }
            }

            if (cityCode && districtData[cityCode]) {
                var districts = districtData[cityCode];
                for (var i = 0; i < districts.length; i++) {
                    var distName = districts[i].name;
                    if (detailText.indexOf(distName) !== -1) {
                        district = distName;
                        console.log('💡 从地址中提取到区县:', district);
                        break;
                    }
                }
            }
        }

        // 如果找到了省市区，更新下拉框
        if (province || city || district) {
            console.log('📍 提取到的省市区:', {province, city, district});

            // 使用 parseAddressToDropdowns 的逻辑，但传入空地址组件
            var $province = $('#' + prefix + 'Province');
            var $city = $('#' + prefix + 'City');
            var $district = $('#' + prefix + 'District');

            if (province) {
                var provinceOption = $province.find('option[data-name="' + province + '"]');
                if (provinceOption.length > 0) {
                    $province.val(provinceOption.val());
                    $province.trigger('change');
                    console.log('✅ 自动更新省份:', province);
                }
            }

            setTimeout(function() {
                if (city) {
                    var cityOption = $city.find('option[data-name="' + city + '"]');
                    if (cityOption.length > 0) {
                        $city.val(cityOption.val());
                        $city.trigger('change');
                        console.log('✅ 自动更新城市:', city);
                    }
                }

                setTimeout(function() {
                    if (district) {
                        var districtOption = $district.find('option[data-name="' + district + '"]');
                        if (districtOption.length > 0) {
                            $district.val(districtOption.val());
                            console.log('✅ 自动更新区县:', district);
                        }
                    }
                }, 200);
            }, 200);
        }
    }

    // 提取详细道路地址
    function extractDetailedAddress(regeocode, fullAddress) {
        try {
            // 优先使用街道乡镇信息
            if (regeocode.streetNumber) {
                var street = regeocode.streetNumber.street || '';
                var number = regeocode.streetNumber.number || '';
                if (street && number) {
                    return street + number;
                }
                if (street) {
                    return street;
                }
            }

            // 如果没有街道信息，尝试使用道路信息
            if (regeocode.road) {
                return regeocode.road;
            }

            // 如果还没有，使用行政区划 + 乡镇
            var township = regeocode.township || '';
            var village = regeocode.village || '';
            var neighborhood = regeocode.neighborhood || '';

            if (township) {
                return township + (village || '') + (neighborhood || '');
            }

            // 最后使用完整地址
            return fullAddress;
        } catch (e) {
            console.error('提取详细地址失败:', e);
            return fullAddress;
        }
    }

    // 页面加载完成后初始化
    $(document).ready(function() {
        // 初始化定位服务和行政区划数据
        initGeolocationAndDistrict();

        // 初始化主地图
        initMainMap();

        console.log('🎉 页面加载完成，大地图已就绪');

        // 监听所有关键输入框的变化
        $('#goodsWeight, #distance, #preferredDroneType').on('input change', calculatePrice);

        // 注意：距离计算已经在 updateStartAddress 和 updateEndAddress 中自动触发
        // 不再需要监听 #startAddress 和 #endAddress 的 blur 事件
    });

    // 计算两地之间的距离
    function calculateDistance() {
        var startLngLat = $('#startLngLat').val();
        var endLngLat = $('#endLngLat').val();

        console.log('🚀 开始计算距离...');
        console.log('出发地经纬度:', startLngLat);
        console.log('目的地经纬度:', endLngLat);

        // 只有当两个地址都有经纬度时才计算
        if (!startLngLat || !endLngLat) {
            console.log('⚠️ 缺少经纬度信息，暂不计算距离');
            return;
        }

        try {
            var startArr = startLngLat.split(',');
            var endArr = endLngLat.split(',');

            var startLng = parseFloat(startArr[0]);
            var startLat = parseFloat(startArr[1]);
            var endLng = parseFloat(endArr[0]);
            var endLat = parseFloat(endArr[1]);

            // 使用高德地图的距离计算（球面距离公式）
            var distance = getDistanceFromLatLonInKm(startLat, startLng, endLat, endLng);

            console.log('✅ 计算结果：' + distance.toFixed(2) + ' km');
            $('#distance').val(distance.toFixed(1));

            // 距离变化后触发价格计算
            calculatePrice();

        } catch (e) {
            console.error('❌ 距离计算失败:', e);
        }
    }

    // Haversine 公式计算两点间距离（单位：km）
    function getDistanceFromLatLonInKm(lat1, lon1, lat2, lon2) {
        var R = 6371; // 地球半径（km）
        var dLat = deg2rad(lat2 - lat1);
        var dLon = deg2rad(lon2 - lon1);
        var a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(deg2rad(lat1)) * Math.cos(deg2rad(lat2)) *
            Math.sin(dLon / 2) * Math.sin(dLon / 2);
        var c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        var d = R * c;
        return d;
    }

    function deg2rad(deg) {
        return deg * (Math.PI / 180);
    }

    // 预估价格计算逻辑（调用后端接口）
    function calculatePrice() {
        // 获取输入值
        const goodsWeight = parseFloat($('#goodsWeight').val()) || 0;
        const distance = parseFloat($('#distance').val()) || 0;
        const droneType = $('#preferredDroneType').val() || '';

        // 输入验证
        if (goodsWeight <= 0 || distance <= 0) {
            $('#estimatedPrice').text('¥ 0.00');
            $('#estimatedPriceInput').val('0.00');
            return;
        }

        // AJAX 调用后端计算接口
        $.ajax({
            url: '${pageContext.request.contextPath}/user/calculatePrice',
            type: 'POST',
            data: {
                goodsWeight: goodsWeight,
                distance: distance,
                droneType: droneType
            },
            dataType: 'json',
            success: function(res) {
                if (res.success) {
                    const price = res.estimatedPrice;
                    $('#estimatedPrice').text('¥ ' + price);
                    $('#estimatedPriceInput').val(price);
                } else {
                    alert(res.msg);
                    $('#estimatedPrice').text('¥ 0.00');
                    $('#estimatedPriceInput').val('0.00');
                }
            },
            error: function() {
                alert('网络异常，价格计算失败！');
                $('#estimatedPrice').text('¥ 0.00');
                $('#estimatedPriceInput').val('0.00');
            }
        });
    }
</script>
</body>
</html>

