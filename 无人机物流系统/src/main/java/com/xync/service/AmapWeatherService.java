package com.xync.service;

import com.xync.pojo.Weather;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class AmapWeatherService {
    
    private static final Logger logger = LoggerFactory.getLogger(AmapWeatherService.class);
    
    @Value("${amap.weather.key}")
    private String apiKey;
    
    @Value("${amap.security.code}")
    private String securityKey;
    
    // 城市编码映射（咸阳市各区）
    // 来源：高德地图行政区划代码
    private static final String[][] CITY_CODES = {
        {"秦都区", "610402"},
        {"杨陵区", "610403"},
        {"渭城区", "610404"}
    };
    
    /**
     * 根据经纬度获取附近 10 公里内的天气
     * @param longitude 经度
     * @param latitude 纬度
     * @return Weather 对象
     */
    public Weather getWeatherByLocation(String longitude, String latitude) {
        try {
            // 使用高德地图逆地理编码获取当前位置的城市信息
            String timestamp = String.valueOf(System.currentTimeMillis());
            String sig = generateLocationSignature(longitude, latitude, timestamp);
            
            String apiUrl = "https://restapi.amap.com/v3/geocode/regeo?" +
                           "location=" + longitude + "," + latitude +
                           "&key=" + apiKey +
                           "&sig=" + sig +
                           "&timestamp=" + timestamp +
                           "&radius=10000" +  // 10 公里范围
                           "&extensions=all";
            
            logger.info("逆地理编码请求 URL: {}", apiUrl);
            
            URL url = new URL(apiUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0");
            
            int responseCode = connection.getResponseCode();
            if (responseCode == 200) {
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), "UTF-8"));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();
                
                JSONObject jsonObject = new JSONObject(response.toString());
                String status = jsonObject.optString("status", "");
                
                if ("1".equals(status)) {
                    JSONObject regeocode = jsonObject.optJSONObject("regeocode");
                    if (regeocode != null) {
                        String address = regeocode.optString("formatted_address", "");
                        JSONObject addressComponent = regeocode.optJSONObject("addressComponent");
                        
                        String city = "";
                        String district = "";
                        if (addressComponent != null) {
                            city = addressComponent.optString("city", "");
                            district = addressComponent.optString("district", "");
                        }
                        
                        logger.info("当前位置：城市={}, 区域={}, 地址={}", city, district, address);
                        
                        // 获取该城市的天气
                        String cityCode = getCityCode(district);
                        if (cityCode == null && !city.isEmpty()) {
                            // 尝试使用城市名
                            cityCode = getCityCode(city);
                        }
                        
                        if (cityCode != null) {
                            return fetchWeatherFromAmap(cityCode, district.isEmpty() ? city : district);
                        }
                    }
                }
            }
            connection.disconnect();
        } catch (Exception e) {
            logger.error("根据位置获取天气失败：{}", e.getMessage(), e);
        }
        
        // 返回默认天气
        return createDefaultWeather("当前位置");
    }
    
    /**
     * 获取指定城市的天气信息
     * @param city 城市名称
     * @return Weather 对象
     */
    public Weather getWeatherByCity(String city) {
        if (city == null || city.trim().isEmpty()) {
            logger.warn("城市名称为空");
            return createDefaultWeather("未知城市");
        }
        
        String cityCode = getCityCode(city.trim());
        
        // 如果没有找到城市编码，直接使用城市名调用高德 API
        // 高德天气 API 支持传入城市名、adcode 和 citycode
        if (cityCode == null) {
            logger.info("未找到城市 {} 的编码，直接使用城市名查询天气", city);
            return fetchWeatherFromAmap(city.trim(), city.trim());
        }
        
        return fetchWeatherFromAmap(cityCode, city);
    }
    
    /**
     * 根据 adcode 获取天气（支持区县级别）
     * @param adcode 区县 adcode
     * @param areaName 显示用的区县名称
     * @return Weather 对象，失败时返回 null
     */
    public Weather getWeatherByAdcode(String adcode, String areaName) {
        if (adcode == null || adcode.trim().isEmpty()) {
            logger.warn("adcode 为空");
            return null;
        }
        
        String displayName = areaName != null ? areaName : adcode;
        logger.info("📍 准备查询 {} ({}) 的天气", displayName, adcode);
        
        // 尝试直接使用 adcode 查询
        Weather weather = fetchWeatherFromAmap(adcode.trim(), displayName);
        
        if (weather == null) {
            logger.warn("⚠️ 使用 adcode {} 查询失败，尝试使用区域名称 {} 查询", adcode, displayName);
            // 如果 adcode 查询失败，尝试使用区域名称
            weather = fetchWeatherFromAmap(displayName, displayName);
        }
        
        return weather;
    }
    
    /**
     * 获取所有预设城市的天气信息
     * @return 天气列表
     */
    public List<Weather> getAllWeathers() {
        logger.info("====== getAllWeathers() 方法被调用 ======");
        List<Weather> weatherList = new ArrayList<>();
        
        logger.info("开始获取高德天气数据，共 {} 个城市", CITY_CODES.length);
        
        for (String[] cityInfo : CITY_CODES) {
            try {
                String cityName = cityInfo[0];
                String cityCode = cityInfo[1];
                
                logger.info("️  开始获取 {} 的天气数据...", cityName);
                
                Weather weather = fetchWeatherFromAmap(cityCode, cityName);
                if (weather != null) {
                    weatherList.add(weather);
                    logger.info("✅ {} 天气数据获取成功：{}", cityName, weather.getWeather());
                }
                
                // 避免请求过快，休眠 200ms
                Thread.sleep(200);
            } catch (InterruptedException e) {
                logger.warn("线程中断：{}", cityInfo[0]);
                Thread.currentThread().interrupt();
                // 失败时添加默认数据
                weatherList.add(createDefaultWeather(cityInfo[0]));
            } catch (Exception e) {
                logger.error("获取区 {} 天气失败：{}", cityInfo[0], e.getMessage());
                // 失败时添加默认数据
                weatherList.add(createDefaultWeather(cityInfo[0]));
            }
        }
        
        logger.info("天气数据获取完成，成功获取 {} 个区", weatherList.size());
        logger.info("====== getAllWeathers() 方法执行完成 ======");
        return weatherList;
    }
    
    /**
     * 从高德 API 获取天气数据
     */
    private Weather fetchWeatherFromAmap(String cityCode, String area) {
        try {
            // 高德 Web Service API 支持直接使用区县 adcode（6位）
            // 不需要转换，直接使用传入的 cityCode
            
            // 高德 Web Service API 不需要 sig 参数，只需要 key 和 city
            String apiUrl = "https://restapi.amap.com/v3/weather/weatherInfo?" +
                           "city=" + cityCode +
                           "&key=" + apiKey +
                           "&extensions=base";
            
            logger.info("📡 天气 API 请求 URL: {}", apiUrl);
            logger.info("📍 城市/区县编码：{}, 区域：{}", cityCode, area);
            
            logger.info("正在获取 {} 的天气数据...", area);
            
            URL url = new URL(apiUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            // 优化：缩短超时时间，避免长时间等待
            connection.setConnectTimeout(5000);  // 连接超时 5 秒
            connection.setReadTimeout(8000);     // 读取超时 8 秒
            connection.setRequestProperty("User-Agent", "Mozilla/5.0");
            
            int responseCode = connection.getResponseCode();
            logger.info("📡 HTTP 响应码：{}", responseCode);
            
            if (responseCode == 200) {
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), "UTF-8"));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();
                
                String responseStr = response.toString();
                logger.info("📥 高德 API 原始响应：{}", responseStr);
                
                JSONObject jsonObject = new JSONObject(responseStr);
                String status = jsonObject.optString("status", "");
                
                if ("1".equals(status)) {
                    JSONArray livesArray = jsonObject.optJSONArray("lives");
                    if (livesArray != null && livesArray.length() > 0) {
                        JSONObject liveObj = livesArray.optJSONObject(0);
                        
                        if (liveObj == null) {
                            logger.warn("高德 API 返回的 live 对象为 null");
                            return null;
                        }
                        
                        Weather weather = new Weather();
                        weather.setArea(area);
                        
                        // 解析天气数据
                        String weatherText = liveObj.optString("weather", "晴");
                        weather.setWeather(weatherText);
                        
                        // 解析温度
                        String temperature = liveObj.optString("temperature", "20");
                        weather.setTemperature(temperature);
                        
                        // 解析湿度
                        String humidity = liveObj.optString("humidity", "50");
                        weather.setHumidity(humidity);
                        
                        // 解析风向
                        String windDirection = liveObj.optString("winddirection", "无持续风向");
                        weather.setWindDirection(windDirection);
                        
                        // 解析风力等级
                        String windPower = liveObj.optString("windpower", "1");
                        try {
                            weather.setWindLevel(Integer.parseInt(windPower));
                        } catch (NumberFormatException e) {
                            weather.setWindLevel(1);
                        }
                        
                        // 生成配送提示和避障建议
                        weather.setTips(generateDeliveryTips(weatherText, weather.getWindLevel()));
                        weather.setObstacleTips(generateObstacleTips(weatherText, weather.getWindLevel(), humidity));
                        
                        // 设置更新时间
                        String publishTime = liveObj.optString("reporttime", "");
                        if (!publishTime.isEmpty()) {
                            try {
                                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
                                weather.setUpdateTime(LocalDateTime.parse(publishTime, formatter));
                            } catch (Exception e) {
                                weather.setUpdateTime(LocalDateTime.now());
                            }
                        } else {
                            weather.setUpdateTime(LocalDateTime.now());
                        }
                        
                        logger.info("成功获取 {} 的天气数据：{}", area, weatherText);
                        return weather;
                    } else {
                        logger.warn("高德 API 返回状态正常但 lives 数组为空：{}", responseStr);
                    }
                } else {
                    logger.warn("高德 API 返回错误状态：{}, info: {}, infocode: {}", 
                               status, 
                               jsonObject.optString("info", ""),
                               jsonObject.optString("infocode", ""));
                }
            } else {
                logger.error("HTTP 错误响应码：{}", responseCode);
            }
            
            connection.disconnect();
            
            // API 调用失败，直接返回 null，不再使用伪数据
            logger.error("❌ 高德 API 调用失败，城市：{}, 编码：{}", area, cityCode);
            return null;
        } catch (Exception e) {
            logger.error("获取高德天气数据异常：{}", e.getMessage(), e);
            // API 调用异常，直接返回 null，不再使用伪数据
            logger.error("❌ 高德 API 调用异常，城市：{}, 编码：{}", area, cityCode);
            return null;
        }
    }
    
    /**
     * 生成配送提示
     */
    private String generateDeliveryTips(String weather, int windLevel) {
        if (weather != null && ("雨".contains(weather) || "雪".contains(weather))) {
            return "雨天路滑，注意飞行安全";
        }
        if (weather != null && "雾".contains(weather)) {
            return "大雾天气，能见度低，建议暂停配送";
        }
        if (windLevel >= 6) {
            return "大风天气，建议暂停配送";
        }
        if (windLevel >= 4) {
            return "风力较大，谨慎飞行";
        }
        return "天气适宜配送";
    }
    
    /**
     * 生成避障建议
     */
    private String generateObstacleTips(String weather, int windLevel, String humidity) {
        if (weather != null && ("雨".contains(weather) || "雪".contains(weather))) {
            return "注意避让高空坠物，保持安全距离";
        }
        if (weather != null && "雾".contains(weather)) {
            return "能见度低，开启避障系统，降低飞行速度";
        }
        if (windLevel >= 6) {
            return "强风可能影响飞行稳定性，建议暂停配送";
        }
        if (humidity != null) {
            try {
                if (Integer.parseInt(humidity) > 90) {
                    return "高湿度环境，注意电子设备防水";
                }
            } catch (NumberFormatException e) {
                // 忽略解析错误
            }
        }
        return "正常飞行，保持常规避障";
    }
    
    /**
     * 创建默认天气数据（用于降级处理）
     */
    private Weather createDefaultWeather(String area) {
        Weather weather = new Weather();
        weather.setArea(area);
        weather.setWeather("晴");
        weather.setTemperature("20");
        weather.setHumidity("50");
        weather.setWindDirection("无持续风向");
        weather.setWindLevel(2);
        weather.setTips("天气适宜配送");
        weather.setObstacleTips("正常飞行，保持常规避障");
        weather.setUpdateTime(LocalDateTime.now());
        return weather;
    }
    
    /**
     * 根据城市名获取城市编码
     */
    private String getCityCode(String city) {
        if (city == null || city.trim().isEmpty()) {
            return null;
        }
        
        for (String[] cityInfo : CITY_CODES) {
            if (cityInfo[0].contains(city) || city.contains(cityInfo[0])) {
                return cityInfo[1];
            }
        }
        
        // 如果没有找到匹配的城市，尝试从城市名提取关键字
        String simpleCity = city.replace("市", "");
        for (String[] cityInfo : CITY_CODES) {
            String simpleName = cityInfo[0].replace("市", "");
            if (simpleCity.equals(simpleName)) {
                return cityInfo[1];
            }
        }
        
        return null;
    }
    
    /**
     * 生成高德 API 请求签名
     * 签名规则：MD5(path + "|" + key + "|" + timestamp + "|" + secret)
     */
    private String generateSignature(String cityCode, String key, String timestamp) {
        try {
            // 构建待签名字符串
            String path = "/v3/weather/weatherInfo";
            String stringToSign = path + "|" + key + "|" + timestamp + "|" + securityKey;
            
            logger.debug("待签名字符串：{}", stringToSign);
            
            // 计算 MD5
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(stringToSign.getBytes("UTF-8"));
            
            // 转换为十六进制字符串
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                String hex = Integer.toHexString(b & 0xff);
                if (hex.length() == 1) {
                    sb.append('0');
                }
                sb.append(hex);
            }
            
            String signature = sb.toString();
            logger.debug("生成的签名：{}", signature);
            return signature;
            
        } catch (Exception e) {
            logger.error("生成签名失败：{}", e.getMessage(), e);
            return "";
        }
    }
    
    /**
     * 生成地理位置 API 请求签名
     * 签名规则：MD5(path + "|" + key + "|" + timestamp + "|" + secret)
     */
    private String generateLocationSignature(String longitude, String latitude, String timestamp) {
        try {
            // 构建待签名字符串
            String path = "/v3/geocode/regeo";
            String stringToSign = path + "|" + apiKey + "|" + timestamp + "|" + securityKey;
            
            logger.debug("待签名字符串：{}", stringToSign);
            
            // 计算 MD5
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(stringToSign.getBytes("UTF-8"));
            
            // 转换为十六进制字符串
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                String hex = Integer.toHexString(b & 0xff);
                if (hex.length() == 1) {
                    sb.append('0');
                }
                sb.append(hex);
            }
            
            String signature = sb.toString();
            logger.debug("生成的位置签名：{}", signature);
            return signature;
            
        } catch (Exception e) {
            logger.error("生成位置签名失败：{}", e.getMessage(), e);
            return "";
        }
    }
}
