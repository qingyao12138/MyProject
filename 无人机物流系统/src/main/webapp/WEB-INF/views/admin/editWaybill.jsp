<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>编辑运单 - 无人机货物运送系统</title>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
    <!-- 引入高德地图公共库 -->
    <script src="${pageContext.request.contextPath}/js/amap-common.js"></script>
    
    <script type="text/javascript">
        window._AMapSecurityConfig = {
            securityJsCode: '${amap_security_code}'
        };
        console.log('🔑 安全密钥已配置');
    </script>
    <script type="text/javascript" src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}&plugin=AMap.Geocoder,AMap.Geolocation,AMap.DistrictSearch,AMap.Autocomplete,AMap.PlaceSearch"></script>
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            background: #f5f5f7;
            min-height: 100vh;
            position: relative;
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

        .header, .container {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 */
        .header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 16px 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            box-shadow: 0 2px 12px rgba(59, 130, 246, 0.2);
            border-radius: 16px;
            margin-bottom: 20px;
        }
        .header h2 {
            font-weight: 600;
            font-size: 18px;
        }
        /* 主容器 */
        .container {
            width: 900px;
            margin: 20px auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            padding: 40px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }
        /* 页面标题 */
        .page-title {
            font-size: 20px;
            color: #1d1d1f;
            font-weight: 600;
            margin-bottom: 32px;
            display: flex;
            align-items: center;
            padding-bottom: 16px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }
        .page-title i {
            color: #3b82f6;
            margin-right: 10px;
            font-size: 22px;
        }
        /* 提示信息 */
        .msg-box {
            margin-bottom: 24px;
            padding: 16px 20px;
            border-radius: 16px;
            font-size: 14px;
            font-weight: 500;
            display: flex;
            align-items: center;
            gap: 10px;
            border: 1px solid;
        }
        .success {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            border-color: rgba(76, 175, 80, 0.2);
        }
        .error {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            border-color: rgba(233, 30, 99, 0.2);
        }
        /* 表单样式 */
        .form-group {
            margin-bottom: 24px;
        }
        .form-label {
            display: block;
            margin-bottom: 10px;
            color: #1d1d1f;
            font-size: 14px;
            font-weight: 600;
            display: flex;
            align-items: center;
        }
        .form-label i {
            color: #3b82f6;
            margin-right: 8px;
            font-size: 14px;
        }
        .form-control {
            width: 100%;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.9);
        }
        .form-control:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        /* 地址选择区域样式 */
        .address-group {
            display: flex;
            gap: 8px;
            align-items: center;
            margin-bottom: 12px;
            position: relative;
        }

        .address-select {
            width: 100px;
            flex-shrink: 0;
        }

        .address-detail {
            flex: 1;
        }
        
        /* 地址输入组 */
        .address-input-group {
            display: flex;
            gap: 6px;
            align-items: center;
            flex: 1;
        }
        
        .address-input-group input {
            flex: 1;
        }

        .location-btn {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            padding: 10px 16px;
            border-radius: 36px;
            cursor: pointer;
            font-size: 13px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 6px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
            white-space: nowrap;
        }

        .location-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }
        
        /* 地图模式切换按钮 */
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
        
        /* 地址联想下拉框 */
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

        /* 地图容器 */
        .map-container {
            width: 100%;
            height: 500px;
            border-radius: 16px;
            margin-top: 12px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            overflow: hidden;
        }
        
        .map-toolbar {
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

        /* 价格展示 */
        .price-display {
            font-size: 24px;
            color: #4caf50;
            font-weight: 700;
            padding: 12px;
            background: rgba(76, 175, 80, 0.1);
            border-radius: 12px;
            text-align: right;
        }

        /* 提示信息 */
        .tip-box {
            background: rgba(59, 130, 246, 0.1);
            border-left: 3px solid #3b82f6;
            border-radius: 12px;
            padding: 12px 16px;
            margin: 16px 0;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .tip-box i {
            color: #3b82f6;
            font-size: 16px;
        }

        .tip-box span {
            font-size: 13px;
            color: #1d1d1f;
        }

        /* 按钮组 */
        .btn-group {
            display: flex;
            gap: 15px;
            margin-top: 12px;
        }
        /* 按钮样式 */
        .btn-submit {
            flex: 1;
            padding: 14px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 8px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }
        .btn-submit:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }
        .btn-back {
            flex: 1;
            padding: 14px;
            background: linear-gradient(135deg, #95a5a6 0%, #bdc3c7 100%);
            color: white;
            text-decoration: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 8px;
            text-align: center;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
        }
        .btn-back:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
        }
    </style>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<!-- 顶部导航 -->
<div class="header">
    <h2>无人机货物运送系统 - 运单管理</h2>
</div>

<div class="container">
    <div class="page-title">
        <i class="fa fa-pencil-square-o"></i> 运单管理系统 - 编辑运单
    </div>

    <!-- 提示信息 -->
    <c:if test="${not empty successMsg}">
        <div class="msg-box success">
            <i class="fa fa-check-circle"></i> ${successMsg}
        </div>
    </c:if>
    <c:if test="${not empty msg}">
        <div class="msg-box error">
            <i class="fa fa-exclamation-circle"></i> ${msg}
        </div>
    </c:if>

    <!-- 编辑运单表单 -->
    <form action="${pageContext.request.contextPath}/admin/editWaybill" method="post" id="editWaybillForm">
        <input type="hidden" name="id" value="${waybill.id}">
    
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-cube"></i> 商品名称
            </label>
            <input type="text" name="goodsName" value="${waybill.goodsName}" required class="form-control">
        </div>
    
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-balance-scale"></i> 商品重量 (kg)
            </label>
            <input type="number" step="0.01" name="goodsWeight" id="goodsWeight" value="${waybill.goodsWeight}" required class="form-control" oninput="calculatePrice()">
        </div>
    
        <!-- 起始地址 -->
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-map-marker-alt"></i> 起始地址
            </label>
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px;">
                <div class="address-group" style="margin-bottom: 0; flex: 1;">
                    <select id="startProvince" class="form-control address-select" onchange="loadStartCity()">
                        <option value="">省份</option>
                    </select>
                    <select id="startCity" class="form-control address-select" onchange="loadStartDistrict()">
                        <option value="">城市</option>
                    </select>
                    <select id="startDistrict" class="form-control address-select">
                        <option value="">区县</option>
                    </select>
                    <div class="address-input-group" style="position: relative; flex: 1;">
                        <input type="text" id="startDetail" class="form-control address-detail" placeholder="详细地址（街道、门牌号），输入后自动搜索">
                        <button type="button" class="location-btn" onclick="getInputLocation('start')">
                            <i class="fas fa-crosshairs"></i> 当前位置
                        </button>
                    </div>
                    <div id="startSuggestionPanel" class="amap-suggestion-panel" style="display: none;"></div>
                </div>
            </div>
            <input type="hidden" id="startAddress" name="startAddress" value="${waybill.startAddress}">
            <input type="hidden" id="startLngLat" name="startLngLat">
            <input type="hidden" id="startAdcode" name="startAdcode">
        </div>
    
        <!-- 目的地址 -->
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-flag"></i> 目的地址
            </label>
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px;">
                <div class="address-group" style="margin-bottom: 0; flex: 1;">
                    <select id="endProvince" class="form-control address-select" onchange="loadEndCity()">
                        <option value="">省份</option>
                    </select>
                    <select id="endCity" class="form-control address-select" onchange="loadEndDistrict()">
                        <option value="">城市</option>
                    </select>
                    <select id="endDistrict" class="form-control address-select">
                        <option value="">区县</option>
                    </select>
                    <div class="address-input-group" style="position: relative; flex: 1;">
                        <input type="text" id="endDetail" class="form-control address-detail" placeholder="详细地址（街道、门牌号），输入后自动搜索">
                        <button type="button" class="location-btn" onclick="getInputLocation('end')">
                            <i class="fas fa-crosshairs"></i> 当前位置
                        </button>
                    </div>
                    <div id="endSuggestionPanel" class="amap-suggestion-panel" style="display: none;"></div>
                </div>
            </div>
            <input type="hidden" id="endAddress" name="endAddress" value="${waybill.endAddress}">
            <input type="hidden" id="endLngLat" name="endLngLat">
            <input type="hidden" id="endAdcode" name="endAdcode">
        </div>
    
        <!-- 地图容器 -->
        <div class="form-group">
            <div class="map-toolbar">
                <label style="min-width: auto; margin: 0; font-weight: 600;">
                    <i class="fas fa-map-marker-alt" style="color: #3b82f6;"></i> 请在地图上选择出发地和目的地
                </label>
                <div class="map-controls">
                    <button type="button" id="btnModeStart" class="map-mode-btn active" onclick="setMapMode('start')">
                        <i class="fa fa-circle-o"></i> 设置出发地
                    </button>
                    <button type="button" id="btnModeEnd" class="map-mode-btn" onclick="setMapMode('end')">
                        <i class="fa fa-circle-o"></i> 设置目的地
                    </button>
                </div>
            </div>
            <div id="mapContainer" class="map-container"></div>
            <div style="margin-top: 10px; padding: 12px 16px; background: rgba(59, 130, 246, 0.1); border-radius: 12px; border-left: 3px solid #3b82f6;">
                <i class="fas fa-info-circle" style="color: #3b82f6;"></i> 
                <span style="font-size: 13px; color: #1d1d1f;">点击上方按钮切换模式，然后在地图上点击即可标记位置，或直接点击定位按钮获取当前位置</span>
            </div>
        </div>
    
        <!-- 预估价格 -->
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-yen"></i> 预估价格 (元)
            </label>
            <div id="estimatedPriceDisplay" class="price-display">¥ 0.00</div>
            <input type="hidden" id="estimatedPrice" name="estimatedPrice" value="${waybill.estimatedPrice}">
        </div>
    
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-tasks"></i> 运单状态
            </label>
            <select name="status" required class="form-control">
                <option value="0" <c:if test="${waybill.status == 0}">selected</c:if>>待审核</option>
                <option value="1" <c:if test="${waybill.status == 1}">selected</c:if>>运送中</option>
                <option value="3" <c:if test="${waybill.status == 3}">selected</c:if>>已完成</option>
                <option value="4" <c:if test="${waybill.status == 4}">selected</c:if>>已取消</option>
                <option value="5" <c:if test="${waybill.status == 5}">selected</c:if>>拒绝</option>
            </select>
        </div>
    
        <div class="form-group">
            <label class="form-label">
                <i class="fas fa-plane"></i> 分配无人机
            </label>
            <select name="droneId" class="form-control">
                <option value="">未分配</option>
                <c:forEach items="${drones}" var="drone">
                    <option value="${drone.id}" <c:if test="${waybill.droneId == drone.id}">selected</c:if>>
                        ${drone.droneCode} (剩余电量：${drone.remainingPower}%)
                    </option>
                </c:forEach>
            </select>
        </div>
    
        <div class="btn-group">
            <button type="submit" class="btn-submit">
                <i class="fas fa-save"></i> 提交修改
            </button>
            <a href="${pageContext.request.contextPath}/admin/allWaybills" class="btn-back">
                <i class="fas fa-arrow-left"></i> 返回列表
            </a>
        </div>
    </form>
</div>

<!-- JavaScript 代码 -->
<script src="https://cdn.bootcdn.net/ajax/libs/jquery/3.6.0/jquery.min.js"></script>
<script>
    // ===== 地图相关变量 =====
    let map = null;
    let geolocation = null;
    let geocoder = null;
    let districtSearch = null;
    let startMarker = null;  // 出发地标记
    let endMarker = null;    // 目的地标记
    let currentMapMode = 'start'; // 当前地图模式：'start' 或 'end'
    let startLngLat = null;  // 出发地经纬度
    let endLngLat = null;    // 目的地经纬度
    let isMapInitialized = false;
    
    // 存储行政区划数据
    let provinceData = [];
    let cityData = {};
    let districtData = {};
    
    // 计费参数
    const BASE_PRICE = 8.0;
    const PRICE_PER_KM = 2.0;
    const PRICE_PER_KG = 1.5;

    // ===== 初始化函数 =====
    $(document).ready(function() {
        initMap();
        initGeolocationAndDistrict();
    });

    // 初始化地图
    function initMap() {
        console.log('🗺️ 初始化地图...');
        if (typeof AMap === 'undefined') {
            console.error('❌ AMap 对象未加载');
            alert('地图服务加载失败，请刷新页面重试');
            return;
        }
        
        map = new AMap.Map('mapContainer', {
            zoom: 15,
            center: [108.7051, 34.3416], // 咸阳市中心
            viewMode: '2D'
            // 不设置 mapStyle，使用高德默认鲜艳色调
        });
        
        // 绑定地图点击事件
        map.on('click', function(e) {
            const lnglat = e.lnglat;
            console.log('🎯 地图被点击，经纬度:', lnglat);
            console.log('🎯 当前地图模式:', currentMapMode);
            getAddressByLngLatForMap(lnglat, currentMapMode);
        });
        
        isMapInitialized = true;
        console.log('✅ 地图初始化完成');
        
        // 延迟初始化运单数据
        setTimeout(function() {
            initWaybillData();
        }, 1000);
    }
    
    // 初始化定位和行政区划
    function initGeolocationAndDistrict() {
        // 地理编码
        geocoder = new AMap.Geocoder({
            city: '全国'
        });
        
        // 定位
        geolocation = new AMap.Geolocation({
            enableHighAccuracy: true,
            timeout: 10000,
            buttonPosition: 'RB',
            buttonOffset: new AMap.Pixel(10, 20),
            zoomToAccuracy: true
        });
        
        // 行政区划查询
        districtSearch = new AMap.DistrictSearch({
            level: 'country',
            subdistrict: 3,
            extensions: 'all'
        });
        
        // 加载全国省市区数据
        console.log('🚀 开始加载全国省市区数据...');
        districtSearch.search('中国', function(status, result) {
            if (status === 'complete') {
                var provinces = result.districtList[0].districtList;
                provinceData = provinces;
                
                // 填充省份下拉框
                fillProvinceSelect(provinces);
                
                // 缓存城市和区县数据
                provinces.forEach(function(province) {
                    if (province.districtList && province.districtList.length > 0) {
                        cityData[province.adcode] = province.districtList;
                        province.districtList.forEach(function(city) {
                            if (city.districtList && city.districtList.length > 0) {
                                districtData[city.adcode] = city.districtList;
                            }
                        });
                    } else {
                        cityData[province.adcode] = [];
                    }
                });
                
                window.provinceDataReady = true;
                console.log('✅ 全国数据加载完成');
            }
        });
        
        // 初始化地址联想功能
        initAutocomplete();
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
    
    // 初始化运单数据
    function initWaybillData() {
        console.log('📋 开始初始化运单数据...');
        
        const startAddress = document.getElementById('startAddress').value;
        const endAddress = document.getElementById('endAddress').value;
        
        console.log('🔍 出发地地址:', startAddress);
        console.log('🔍 目的地地址:', endAddress);
        
        // 如果有地址，通过地理编码获取经纬度
        if (startAddress && startAddress.trim()) {
            geocoder.getLocation(startAddress, function(status, result) {
                if (status === 'complete' && result.info === 'OK') {
                    const geocode = result.geocodes[0];
                    if (geocode && geocode.location) {
                        const lng = geocode.location.lng;
                        const lat = geocode.location.lat;
                        startLngLat = new AMap.LngLat(lng, lat);
                        document.getElementById('startLngLat').value = lng + ',' + lat;
                        console.log('✅ 出发地址地理编码成功:', lng, lat);
                        addMarker(lnglat, 'start');
                        checkAndCalculatePrice();
                    }
                }
            });
        }
        
        if (endAddress && endAddress.trim()) {
            geocoder.getLocation(endAddress, function(status, result) {
                if (status === 'complete' && result.info === 'OK') {
                    const geocode = result.geocodes[0];
                    if (geocode && geocode.location) {
                        const lng = geocode.location.lng;
                        const lat = geocode.location.lat;
                        endLngLat = new AMap.LngLat(lng, lat);
                        document.getElementById('endLngLat').value = lng + ',' + lat;
                        console.log('✅ 目的地址地理编码成功:', lng, lat);
                        addMarker(lnglat, 'end');
                        checkAndCalculatePrice();
                    }
                }
            });
        }
    }
    
    // 检查并计算价格
    function checkAndCalculatePrice() {
        if (startLngLat && endLngLat) {
            calculateDistanceAndPrice();
        }
    }
    
    // 设置地图模式
    function setMapMode(mode) {
        console.log('🗺️ 切换地图模式:', mode);
        currentMapMode = mode;
        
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
    
    // 添加标记点（使用绿色定位标点）
    function addMarker(lnglat, type) {
        if (type === 'start') {
            if (startMarker) {
                map.remove(startMarker);
            }
            // 使用绿色定位标点
            startMarker = new AMap.Marker({
                position: lnglat,
                map: map,
                draggable: false,
                content: createGreenMarkerContent(),
                offset: new AMap.Pixel(-16, -16),
                title: '出发地'
            });
        } else {
            if (endMarker) {
                map.remove(endMarker);
            }
            // 使用绿色定位标点
            endMarker = new AMap.Marker({
                position: lnglat,
                map: map,
                draggable: false,
                content: createGreenMarkerContent(),
                offset: new AMap.Pixel(-16, -16),
                title: '目的地'
            });
        }
    }

    // 根据经纬度获取地址（用于地图点击）
    function getAddressByLngLatForMap(lnglat, prefix) {
        console.log('🏠 开始解析地址:', lnglat, 'prefix:', prefix);
        geocoder.getAddress(lnglat, function(status, result) {
            if (status === 'complete' && result.info === 'OK') {
                const addressComponent = result.regeocode.addressComponent;
                const formattedAddress = result.regeocode.formattedAddress;
                console.log('✅ 地址解析成功:', formattedAddress);
                
                // 提取详细地址
                let detail = '';
                const district = addressComponent.district;
                if (district && formattedAddress.includes(district)) {
                    const parts = formattedAddress.split(district);
                    if (parts.length > 1 && parts[1].trim()) {
                        detail = parts[1].trim();
                    }
                }
                if (!detail) {
                    detail = addressComponent.streetNumber || addressComponent.street || addressComponent.township || '';
                }
                
                // 填充省市区和详细地址
                fillProvinceCityDistrict(prefix, addressComponent.province, addressComponent.city, addressComponent.district, function() {
                    $('#' + prefix + 'Detail').val(detail);
                    $('#' + prefix + 'Address').val(formattedAddress);
                    $('#' + prefix + 'LngLat').val(lnglat.lng + ',' + lnglat.lat);
                    
                    if (prefix === 'start') {
                        startLngLat = lnglat;
                        addMarker(lnglat, 'start');
                    } else {
                        endLngLat = lnglat;
                        addMarker(lnglat, 'end');
                    }
                    
                    checkAndCalculatePrice();
                });
            } else {
                console.error('❌ 地址解析失败:', result);
                alert('无法解析当前位置，请手动选择地址');
            }
        });
    }
    
    // 辅助函数：级联填充省市区
    function fillProvinceCityDistrict(prefix, province, city, district, callback) {
        console.log('🔧 开始级联填充', prefix, '的省市区:', { province, city, district });
        
        // 1. 选中省份
        const provinceSelect = document.getElementById(prefix + 'Province');
        let provinceFound = false;
        for (let i = 0; i < provinceSelect.options.length; i++) {
            if (provinceSelect.options[i].text === province) {
                provinceSelect.selectedIndex = i;
                provinceFound = true;
                break;
            }
        }
        
        if (!provinceFound) {
            if (callback) callback();
            return;
        }
        
        // 2. 加载城市数据
        loadCity(prefix + 'Province', prefix + 'City', prefix + 'District', function() {
            // 3. 选中城市
            const citySelect = document.getElementById(prefix + 'City');
            let cityFound = false;
            for (let i = 0; i < citySelect.options.length; i++) {
                if (citySelect.options[i].text === city) {
                    citySelect.selectedIndex = i;
                    cityFound = true;
                    break;
                }
            }
            
            if (!cityFound) {
                if (callback) callback();
                return;
            }
            
            // 4. 加载区县数据
            loadDistrict(prefix + 'City', prefix + 'District', function() {
                // 5. 选中区县
                const districtSelect = document.getElementById(prefix + 'District');
                for (let i = 0; i < districtSelect.options.length; i++) {
                    if (districtSelect.options[i].text === district) {
                        districtSelect.selectedIndex = i;
                        break;
                    }
                }
                if (callback) callback();
            });
        });
    }

    // 为输入框获取当前位置
    function getInputLocation(prefix) {
        console.log('📍 正在获取当前位置用于', prefix, '输入框...');
        
        var $btn = $('#' + prefix + 'Detail').siblings('.location-btn');
        $btn.html('<i class="fas fa-spinner fa-spin"></i> 定位中...');
        
        if (!geolocation) {
            alert('定位服务未初始化，请稍后重试');
            $btn.html('<i class="fas fa-crosshairs"></i> 当前位置');
            return;
        }
        
        geolocation.getCurrentPosition(function(status, result) {
            if ((status === 0 || status === 'complete') && (result.info === 'SUCCESS' || result.info === 'OK')) {
                var lnglat = new AMap.LngLat(result.position.lng, result.position.lat);
                
                // 获取地址并填充
                getAddressByLngLatForInput(lnglat, prefix);
                
                // 移动地图中心点到当前位置
                map.setCenter(lnglat);
                
                $btn.html('<i class="fa fa-check"></i> 定位成功');
                setTimeout(function() {
                    $btn.html('<i class="fas fa-crosshairs"></i> 当前位置');
                }, 2000);
            } else {
                var errorMsg = result && result.message ? result.message : '定位失败';
                alert('定位失败：' + errorMsg + '\n\n💡 请在地图上手动点击选择位置');
                $btn.html('<i class="fas fa-crosshairs"></i> 当前位置');
            }
        });
    }
    
    // 根据经纬度获取地址（用于输入框）
    function getAddressByLngLatForInput(lnglat, prefix) {
        geocoder.getAddress(lnglat, function(status, result) {
            if (status === 'complete' && result.info === 'OK') {
                const addressComponent = result.regeocode.addressComponent;
                const formattedAddress = result.regeocode.formattedAddress;
                
                // 提取详细地址
                let detail = '';
                const district = addressComponent.district;
                if (district && formattedAddress.includes(district)) {
                    const parts = formattedAddress.split(district);
                    if (parts.length > 1 && parts[1].trim()) {
                        detail = parts[1].trim();
                    }
                }
                if (!detail) {
                    detail = addressComponent.streetNumber || addressComponent.street || addressComponent.township || '';
                }
                
                // 填充省市区和详细地址
                fillProvinceCityDistrict(prefix, addressComponent.province, addressComponent.city, addressComponent.district, function() {
                    $('#' + prefix + 'Detail').val(detail);
                    $('#' + prefix + 'Address').val(formattedAddress);
                    $('#' + prefix + 'LngLat').val(lnglat.lng + ',' + lnglat.lat);
                    
                    if (prefix === 'start') {
                        startLngLat = lnglat;
                        addMarker(lnglat, 'start');
                    } else {
                        endLngLat = lnglat;
                        addMarker(lnglat, 'end');
                    }
                    
                    checkAndCalculatePrice();
                });
            } else {
                alert('无法获取详细地址，请手动选择');
            }
        });
    }
    
    // ===== 省市区联动加载函数 =====
    function loadStartCity() {
        loadCity('startProvince', 'startCity', 'startDistrict');
    }
    
    function loadStartDistrict() {
        loadDistrict('startCity', 'startDistrict');
    }
    
    function loadEndCity() {
        loadCity('endProvince', 'endCity', 'endDistrict');
    }
    
    function loadEndDistrict() {
        loadDistrict('endCity', 'endDistrict');
    }
    
    // 通用加载城市方法
    function loadCity(provinceId, cityId, districtId, callback) {
        const provinceSelect = document.getElementById(provinceId);
        const citySelect = document.getElementById(cityId);
        const districtSelect = document.getElementById(districtId);

        citySelect.innerHTML = '<option value="">城市</option>';
        districtSelect.innerHTML = '<option value="">区县</option>';

        const selectedProvince = provinceSelect.options[provinceSelect.selectedIndex];
        if (selectedProvince.value) {
            const district = new AMap.DistrictSearch({
                level: 'province',
                subdistrict: 1
            });

            district.search(selectedProvince.text, function(status, result) {
                if (status === 'complete') {
                    const districts = result.districtList[0].districtList;
                    districts.forEach(function(district) {
                        const option = document.createElement('option');
                        option.value = district.adcode;
                        option.text = district.name;
                        citySelect.appendChild(option);
                    });
                    if (callback) callback();
                } else {
                    if (callback) callback();
                }
            });
        } else {
            if (callback) callback();
        }
    }

    // 通用加载区县方法
    function loadDistrict(cityId, districtId, callback) {
        const citySelect = document.getElementById(cityId);
        const districtSelect = document.getElementById(districtId);

        districtSelect.innerHTML = '<option value="">区县</option>';

        const selectedCity = citySelect.options[citySelect.selectedIndex];
        if (selectedCity.value) {
            const district = new AMap.DistrictSearch({
                level: 'city',
                subdistrict: 1
            });

            district.search(selectedCity.text, function(status, result) {
                if (status === 'complete') {
                    const districts = result.districtList[0].districtList;
                    districts.forEach(function(district) {
                        const option = document.createElement('option');
                        option.value = district.adcode;
                        option.text = district.name;
                        districtSelect.appendChild(option);
                    });
                    if (callback) callback();
                } else {
                    if (callback) callback();
                }
            });
        } else {
            if (callback) callback();
        }
    }

    // 计算距离和价格
    function calculateDistanceAndPrice() {
        console.log('🚀 开始计算距离和价格...');
        
        if (!startLngLat || !endLngLat) {
            console.log('⚠️ 缺少经纬度信息，暂不计算距离');
            return;
        }
        
        try {
            // 使用 Haversine 公式计算距离
            var distance = getDistanceFromLatLonInKm(
                startLngLat.lat, startLngLat.lng, 
                endLngLat.lat, endLngLat.lng
            );
            
            console.log('✅ 距离计算完成:', distance.toFixed(2), 'km');
            calculatePriceByDistance(distance);
            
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
            Math.sin(dLat/2) * Math.sin(dLat/2) +
            Math.cos(deg2rad(lat1)) * Math.cos(deg2rad(lat2)) * 
            Math.sin(dLon/2) * Math.sin(dLon/2);
        var c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1-a));
        var d = R * c;
        return d;
    }
    
    function deg2rad(deg) {
        return deg * (Math.PI/180);
    }

    // 根据距离计算价格
    function calculatePriceByDistance(distance) {
        const weight = parseFloat(document.getElementById('goodsWeight').value) || 0;
        const basePrice = BASE_PRICE;
        const distancePrice = distance * PRICE_PER_KM;
        const weightPrice = weight * PRICE_PER_KG;
        const totalPrice = basePrice + distancePrice + weightPrice;

        updatePriceDisplay(totalPrice);
    }

    // 计算价格（当重量变化时）
    function calculatePrice() {
        if (startLngLat && endLngLat) {
            const distance = map.getDistance(startLngLat, endLngLat) / 1000;
            calculatePriceByDistance(distance);
        }
    }

    // 更新价格显示
    function updatePriceDisplay(price) {
        const display = document.getElementById('estimatedPriceDisplay');
        const input = document.getElementById('estimatedPrice');
        const formattedPrice = '¥ ' + price.toFixed(2);
        display.textContent = formattedPrice;
        input.value = price.toFixed(2);
    }

    // ===== 地址联想搜索功能 =====
    function initAutocomplete() {
        console.log('🔍 开始初始化地址搜索（实时模式）...');
        
        var startTimer = null;
        var endTimer = null;
        
        // 出发地地址输入框 - 实时搜索
        $('#startDetail').on('input', function() {
            var keyword = $(this).val().trim();
            if (startTimer) clearTimeout(startTimer);
            if (keyword.length < 2) {
                $('#startSuggestionPanel').hide().empty();
                return;
            }
            startTimer = setTimeout(function() {
                searchAddressRealtime(keyword, 'start');
            }, 300);
        });
        
        // 目的地地址输入框 - 实时搜索
        $('#endDetail').on('input', function() {
            var keyword = $(this).val().trim();
            if (endTimer) clearTimeout(endTimer);
            if (keyword.length < 2) {
                $('#endSuggestionPanel').hide().empty();
                return;
            }
            endTimer = setTimeout(function() {
                searchAddressRealtime(keyword, 'end');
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
    }
    
    // 实时搜索地址
    function searchAddressRealtime(keyword, prefix) {
        if (!keyword || keyword.length < 2) {
            $('#' + prefix + 'SuggestionPanel').hide().empty();
            return;
        }
        
        var placeSearch = new AMap.PlaceSearch({
            pageSize: 8,
            pageIndex: 1,
            city: '全国',
            extensions: 'base'
        });
        
        placeSearch.search(keyword, function(status, result) {
            if (status === 'complete' && result.poiList && result.poiList.count > 0) {
                var pois = result.poiList.pois;
                displaySuggestions(pois, prefix);
            } else {
                $('#' + prefix + 'SuggestionPanel').hide().empty();
            }
        });
    }
    
    // 显示建议列表
    function displaySuggestions(pois, prefix) {
        var $panel = $('#' + prefix + 'SuggestionPanel');
        $panel.empty();
        
        pois.forEach(function(poi) {
            var $item = $('<div class="amap-suggestion-item"></div>');
            var $name = $('<div class="suggestion-name"></div>');
            $name.html('<span class="suggestion-location-icon"></span>' + poi.name);
            
            if (poi.address) {
                var $address = $('<div class="suggestion-address">' + poi.address + '</div>');
                $item.append($address);
            }
            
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
                var location = poi.location;
                if (location) {
                    geocoder.getAddress(location, function(status, result) {
                        if (status === 'complete' && result.info === 'OK') {
                            const addressComponent = result.regeocode.addressComponent;
                            const formattedAddress = result.regeocode.formattedAddress;
                            
                            let detail = '';
                            const district = addressComponent.district;
                            if (district && formattedAddress.includes(district)) {
                                const parts = formattedAddress.split(district);
                                if (parts.length > 1 && parts[1].trim()) {
                                    detail = parts[1].trim();
                                }
                            }
                            if (!detail) {
                                detail = addressComponent.streetNumber || addressComponent.street || addressComponent.township || '';
                            }
                            
                            fillProvinceCityDistrict(prefix, addressComponent.province, addressComponent.city, addressComponent.district, function() {
                                $('#' + prefix + 'Detail').val(detail);
                                $('#' + prefix + 'Address').val(formattedAddress);
                                $('#' + prefix + 'LngLat').val(location.lng + ',' + location.lat);
                                
                                if (prefix === 'start') {
                                    startLngLat = location;
                                    addMarker(location, 'start');
                                } else {
                                    endLngLat = location;
                                    addMarker(location, 'end');
                                }
                                
                                checkAndCalculatePrice();
                            });
                        }
                    });
                }
                $panel.hide().empty();
            });
            
            $panel.append($item);
        });
        
        $panel.show();
    }

    // 加载省份数据
    function loadProvince() {
        console.log('🗺️ 开始加载省份数据...');
        const district = new AMap.DistrictSearch({
            level: 'country',
            subdistrict: 1
        });

        district.search('中国', function(status, result) {
            console.log('📊 省份加载结果:', status);
            if (status === 'complete') {
                const provinceSelect = document.getElementById('startProvince');
                const endProvinceSelect = document.getElementById('endProvince');
                const districts = result.districtList[0].districtList;
                console.log('✅ 获取到省份数量:', districts.length);

                districts.forEach(function(district) {
                    const option = document.createElement('option');
                    option.value = district.adcode;
                    option.text = district.name;
                    provinceSelect.appendChild(option);
                    
                    // 同步到目的地省份下拉框
                    const endOption = document.createElement('option');
                    endOption.value = district.adcode;
                    endOption.text = district.name;
                    endProvinceSelect.appendChild(endOption);
                });
                console.log('✅ 省份数据加载完成');
            } else {
                console.error('❌ 省份数据加载失败:', result);
            }
        });
    }

    // 加载出发地城市
    function loadStartCity() {
        loadCity('startProvince', 'startCity', 'startDistrict');
    }

    // 加载出发地区县
    function loadStartDistrict() {
        loadDistrict('startCity', 'startDistrict');
    }

    // 加载目的地城市
    function loadEndCity() {
        loadCity('endProvince', 'endCity', 'endDistrict');
    }

    // 加载目的地区县
    function loadEndDistrict() {
        loadDistrict('endCity', 'endDistrict');
    }

    // 通用加载城市方法
    function loadCity(provinceId, cityId, districtId, callback) {
        const provinceSelect = document.getElementById(provinceId);
        const citySelect = document.getElementById(cityId);
        const districtSelect = document.getElementById(districtId);

        // 清空城市和区县
        citySelect.innerHTML = '<option value="">城市</option>';
        districtSelect.innerHTML = '<option value="">区县</option>';

        const selectedProvince = provinceSelect.options[provinceSelect.selectedIndex];
        if (selectedProvince.value) {
            const district = new AMap.DistrictSearch({
                level: 'province',
                subdistrict: 1
            });

            district.search(selectedProvince.text, function(status, result) {
                if (status === 'complete') {
                    const districts = result.districtList[0].districtList;
                    districts.forEach(function(district) {
                        const option = document.createElement('option');
                        option.value = district.adcode;
                        option.text = district.name;
                        citySelect.appendChild(option);
                    });
                    console.log('✅ 城市数据加载完成，数量：' + districts.length);
                    if (callback) callback();
                } else {
                    console.error('❌ 城市数据加载失败:', result);
                    if (callback) callback();
                }
            });
        } else {
            if (callback) callback();
        }
    }

    // 通用加载区县方法
    function loadDistrict(cityId, districtId, callback) {
        const citySelect = document.getElementById(cityId);
        const districtSelect = document.getElementById(districtId);

        // 清空区县
        districtSelect.innerHTML = '<option value="">区县</option>';

        const selectedCity = citySelect.options[citySelect.selectedIndex];
        if (selectedCity.value) {
            const district = new AMap.DistrictSearch({
                level: 'city',
                subdistrict: 1
            });

            district.search(selectedCity.text, function(status, result) {
                if (status === 'complete') {
                    const districts = result.districtList[0].districtList;
                    districts.forEach(function(district) {
                        const option = document.createElement('option');
                        option.value = district.adcode;
                        option.text = district.name;
                        districtSelect.appendChild(option);
                    });
                    console.log('✅ 区县数据加载完成，数量：' + districts.length);
                    if (callback) callback();
                } else {
                    console.error('❌ 区县数据加载失败:', result);
                    if (callback) callback();
                }
            });
        } else {
            if (callback) callback();
        }
    }

    // 页面加载完成后初始化
    $(document).ready(function() {
        // 延迟初始化地图，确保 API 已加载
        setTimeout(function() {
            console.log('🔍 检查 AMap:', typeof AMap);
            if (typeof AMap !== 'undefined') {
                console.log('✅ AMap 已加载，初始化地图和省份数据');
                initMap();
                // loadProvince() 已移除，省份数据在 initGeolocationAndDistrict 中一次性加载
            } else {
                console.error('❌ 高德地图 API 加载失败');
                alert('地图加载失败，请刷新页面重试');
            }
        }, 1000);
    });
</script>
</body>
</html>