package com.xync.controller;

import com.xync.constant.SystemConstants;
import com.xync.pojo.*;
import com.xync.service.AdminService;
import com.xync.service.AmapWeatherService;
import com.xync.service.DroneTypeConfigService;
import com.xync.service.UserService;
import com.xync.util.WeatherUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理员端控制器
 * 
 * 功能模块：
 * 1. 管理员后台首页
 * 2. 用户管理（增删改查）
 * 3. 运单管理（审核、编辑、轨迹查看）
 * 4. 无人机管理（增删改查、实时监控）
 * 5. 天气信息查询（高德 API）
 * 6. 语音控制管理
 * 7. 无人机位置与轨迹 API
 */
@Controller
@RequestMapping("/admin")
public class AdminController {
    
    private static final Logger logger = LoggerFactory.getLogger(AdminController.class);

    @Autowired
    private AdminService adminService;
    @Autowired
    private UserService userService;
    @Autowired
    private DroneTypeConfigService droneTypeConfigService;
    @Autowired
    private AmapWeatherService amapWeatherService;
    
    // ========== 管理员首页 ==========
    
    /**
     * 管理员后台首页
     */
    @GetMapping("/index")
    public String adminIndex(HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        // 校验是否为管理员
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        return "admin/index";
    }

    // ========== 用户管理 ==========

    /**
     * 跳转到添加管理员页面
     */
    @GetMapping("/toAddAdmin")
    public String toAddAdmin(HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        return "admin/addAdmin";
    }

    /**
     * 提交添加管理员
     */
    @PostMapping("/addAdmin")
    public String addAdmin(
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            @RequestParam(value = "phone", required = false) String phone,
            @RequestParam(value = "address", required = false) String address,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        // 校验用户名是否存在
        if (userService.checkUsername(username)) {
            model.addAttribute("msg", "用户名已存在！");
            return "admin/addAdmin";
        }

        User admin = new User();
        admin.setUsername(username);
        admin.setPassword(password);
        admin.setPhone(phone == null ? "" : phone);
        admin.setAddress(address == null ? "" : address);

        boolean success = adminService.addAdmin(admin);
        if (success) {
            model.addAttribute("successMsg", "管理员添加成功！");
        } else {
            model.addAttribute("msg", "添加失败，请重试！");
        }
        return "admin/addAdmin";
    }

    /**
     * 查看所有用户信息（支持按角色筛选、模糊搜索）
     * @param roleId 角色 ID 筛选（可选）
     * @param keyword 搜索关键词（可选）
     */
    @GetMapping("/allUsers")
    public String allUsers(
            @RequestParam(value = "roleId", required = false) Integer roleId,
            @RequestParam(value = "keyword", required = false) String keyword,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        List<User> userList;
        // 1. 有搜索关键词时优先搜索
        if (keyword != null && !keyword.trim().isEmpty()) {
            userList = adminService.searchUsers(keyword.trim(), roleId);
        }
        // 2. 按角色筛选
        else if (roleId != null) {
            userList = adminService.findUsersByRole(roleId);
        }
        // 3. 默认查所有
        else {
            userList = adminService.findAllUsers();
        }

        model.addAttribute("users", userList);
        model.addAttribute("selectedRoleId", roleId); // 回显选中的角色
        model.addAttribute("keyword", keyword); // 回显搜索关键词
        return "admin/allUsers";
    }

    /**
     * 跳转到编辑用户页面
     */
    @GetMapping("/toEditUser/{id}")
    public String toEditUser(@PathVariable("id") Integer id, Model model, HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        User user = userService.findById(id);
        model.addAttribute("user", user);
        return "admin/editUser";
    }

    /**
     * 提交编辑用户信息
     */
    @PostMapping("/editUser")
    public String editUser(
            @RequestParam("id") Integer id,
            @RequestParam("phone") String phone,
            @RequestParam("address") String address,
            @RequestParam("roleId") Integer roleId,
            @RequestParam("status") Integer status,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        User user = new User();
        user.setId(id);
        user.setPhone(phone);
        user.setAddress(address);
        user.setRoleId(roleId);
        user.setStatus(status);

        boolean success = adminService.updateUser(user);
        if (success) {
            model.addAttribute("successMsg", "用户信息修改成功！");
        } else {
            model.addAttribute("msg", "修改失败，请重试！");
        }
        // 回显用户信息
        model.addAttribute("user", userService.findById(id));
        return "admin/editUser";
    }

    // ========== 运单管理 ==========

    /**
     * 查看所有运单物流信息（支持状态筛选+模糊搜索+价格区间）
     */
    @GetMapping("/allWaybills")
    public String allWaybills(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "minPrice", required = false) BigDecimal minPrice,
            @RequestParam(value = "maxPrice", required = false) BigDecimal maxPrice,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        List<Waybill> waybillList = adminService.findAllWaybills(status, keyword, minPrice, maxPrice);
        model.addAttribute("waybills", waybillList);
        model.addAttribute("selectedStatus", status); // 回显选中的状态
        model.addAttribute("keyword", keyword); // 回显搜索关键词
        model.addAttribute("minPrice", minPrice); // 回显最低价格
        model.addAttribute("maxPrice", maxPrice); // 回显最高价格
        return "admin/allWaybills";
    }

    /**
     * 审核运单（result=1通过，其他拒绝）
     */
    @GetMapping("/auditWaybill/{id}/{result}")
    public String auditWaybill(
            @PathVariable("id") Integer id,
            @PathVariable("result") Integer result,
            HttpSession session,
            Model model
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        boolean success = adminService.auditWaybill(id, result);
        if (success) {
            if (result == 1) {
                model.addAttribute("successMsg", "运单审核通过，已自动分配无人机并开始运送！");
            } else {
                model.addAttribute("successMsg", "运单审核拒绝！");
            }
        } else {
            model.addAttribute("msg", "审核失败：无可用无人机或运单状态异常！");
        }
        // 刷新运单列表（带原有搜索条件）
        List<Waybill> waybillList = adminService.findAllWaybills(null, null, null, null);
        model.addAttribute("waybills", waybillList);
        return "admin/allWaybills";
    }

    /**
     * 跳转到编辑运单页面
     */
    @GetMapping("/toEditWaybill/{id}")
    public String toEditWaybill(@PathVariable("id") Integer id, Model model, HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        // 查询运单详情（优化：直接按 ID 查询，避免全表扫描）
        Waybill waybill = adminService.findWaybillById(id);
        // 查询所有无人机（用于分配）
        List<Drone> drones = adminService.findAllDrones();
        model.addAttribute("waybill", waybill);
        model.addAttribute("drones", drones);
        return "admin/editWaybill";
    }

    /**
     * 提交编辑运单信息
     */
    @PostMapping("/editWaybill")
    public String editWaybill(
            @RequestParam("id") Integer id,
            @RequestParam("goodsName") String goodsName,
            @RequestParam("goodsWeight") BigDecimal goodsWeight,
            @RequestParam("startAddress") String startAddress,
            @RequestParam("endAddress") String endAddress,
            @RequestParam("estimatedPrice") BigDecimal estimatedPrice,
            @RequestParam("status") Integer status,
            @RequestParam(value = "droneId", required = false) Integer droneId,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        Waybill waybill = new Waybill();
        waybill.setId(id);
        waybill.setGoodsName(goodsName);
        waybill.setGoodsWeight(goodsWeight);
        waybill.setStartAddress(startAddress);
        waybill.setEndAddress(endAddress);
        waybill.setEstimatedPrice(estimatedPrice);
        waybill.setStatus(status);
        waybill.setDroneId(droneId);

        boolean success = adminService.updateWaybill(waybill);
        if (success) {
            model.addAttribute("successMsg", "运单信息修改成功！");
        } else {
            model.addAttribute("msg", "修改失败，请重试！");
        }
        // 回显运单和无人机列表（优化：直接按 ID 查询）
        waybill = adminService.findWaybillById(id);
        List<Drone> drones = adminService.findAllDrones();
        model.addAttribute("waybill", waybill);
        model.addAttribute("drones", drones);
        return "admin/editWaybill";
    }


    /**
     * 查看运单轨迹（仅运送中状态）
     */
    @GetMapping("/waybillTrace/{id}")
    public String waybillTrace(
            @PathVariable("id") Integer id,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        // 校验运单状态是否为运送中（status=1）
        Waybill waybill = adminService.findWaybillById(id);
        if (waybill == null || waybill.getStatus() != 1) {
            model.addAttribute("msg", "仅可查看运送中订单的物流轨迹！");
            List<Waybill> waybillList = adminService.findAllWaybills(null, null, null, null);
            model.addAttribute("waybills", waybillList);
            return "admin/allWaybills";
        }
        // 查询轨迹
        List<WaybillTrace> traces = adminService.getWaybillTraces(id);
        model.addAttribute("waybill", waybill);
        model.addAttribute("traces", traces);
        return "admin/waybillTraceNew";
    }

    // ========== 无人机管理 ==========

    /**
     * 查看所有无人机状态及位置（支持搜索）
     */
    @GetMapping("/allDrones")
    public String allDrones(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        List<Drone> droneList;
        // 1. 有搜索关键词时优先搜索
        if (keyword != null && !keyword.trim().isEmpty()) {
            droneList = adminService.searchDrones(keyword.trim(), status);
        }
        // 2. 按状态筛选
        else if (status != null) {
            droneList = adminService.searchDrones(null, status);
        }
        // 3. 默认查所有
        else {
            droneList = adminService.findAllDrones();
        }

        model.addAttribute("drones", droneList);
        model.addAttribute("selectedStatus", status); // 回显选中的状态
        model.addAttribute("keyword", keyword); // 回显搜索关键词
        return "admin/allDrones";
    }


    /**
     * 查看单架无人机详情（实时位置、电量、航程等）
     */
    @GetMapping("/droneDetail/{id}")
    public String droneDetail(@PathVariable("id") Integer id, Model model, HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        Drone drone = adminService.findDroneById(id);
        model.addAttribute("drone", drone);
        return "admin/droneDetail";
    }

    /**
     * 跳转到无人机实时位置页面
     */
    @GetMapping("/dronePlace/{id}")
    public String toDronePlace(@PathVariable("id") Integer id, Model model, HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        model.addAttribute("droneId", id); // 将无人机ID添加到模型中
        return "admin/dronePlace"; // 返回页面
    }
    
    /**
     * AJAX获取无人机位置信息
     */
    @GetMapping("/droneLocation/{id}")
    @ResponseBody
    public Map<String, Object> getDroneLocation(@PathVariable("id") Integer id) {
        // 调用 Service 层的统一方法，避免代码重复
        return adminService.getDroneLocationInfo(id);
    }

    /**
     * 跳转到添加无人机页面
     */
    @GetMapping("/toAddDrone")
    public String toAddDrone(Model model, HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        // 查询所有无人机类型配置
        List<DroneTypeConfig> typeConfigs = droneTypeConfigService.findAllConfigs();
        model.addAttribute("typeConfigs", typeConfigs);

        return "admin/addDrone";
    }
    
    /**
     * 提交添加无人机
     */
    @PostMapping("/addDrone")
    public String addDrone(
            @RequestParam("droneCode") String droneCode,
            @RequestParam("status") Integer status,
            @RequestParam("remainingPower") Integer remainingPower,
            @RequestParam("typeConfigId") Integer typeConfigId,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        // 根据选择的类型配置 ID 查询配置
        DroneTypeConfig config = droneTypeConfigService.findById(typeConfigId);

        Drone drone = new Drone();
        drone.setDroneCode(droneCode);
        drone.setStatus(status);
        drone.setUpdateTime(LocalDateTime.now());
        drone.setRemainingPower(remainingPower);
        drone.setTypeConfigId(typeConfigId);

        boolean success = adminService.addDrone(drone);
        if (success) {
            model.addAttribute("successMsg", "无人机添加成功！");
        } else {
            model.addAttribute("msg", "添加失败，请重试！");
        }
        return "admin/addDrone";
    }
    /**
     * 删除无人机
     */
    @GetMapping("/deleteDrone/{id}")
    public String deleteDrone(
            @PathVariable("id") Integer id,
            HttpSession session,
            Model model
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        boolean success = adminService.deleteDrone(id);
        if (success) {
            session.setAttribute("successMsg", "无人机删除成功！");
        } else {
            session.setAttribute("errorMsg", "删除失败，请重试！");
        }
        return "redirect:/admin/allDrones";
    }
    
    /**
     * 跳转到编辑无人机页面
     */
    @GetMapping("/toEditDrone/{id}")
    public String toEditDrone(
            @PathVariable("id") Integer id,
            Model model,
            HttpSession session
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        // 查询无人机详情
        Drone drone = adminService.findDroneById(id);
        if (drone == null) {
            session.setAttribute("errorMsg", "无人机不存在！");
            return "redirect:/admin/allDrones";
        }

        // 查询所有无人机类型配置
        List<DroneTypeConfig> typeConfigs = droneTypeConfigService.findAllConfigs();

        model.addAttribute("drone", drone);
        model.addAttribute("typeConfigs", typeConfigs);

        return "admin/editDrone";
    }
    /**
     * 提交编辑无人机
     */
    @PostMapping("/editDrone")
    public String editDrone(
            @RequestParam("id") Integer id,
            @RequestParam("droneCode") String droneCode,
            @RequestParam("status") Integer status,
            @RequestParam("remainingPower") Integer remainingPower,
            @RequestParam("typeConfigId") Integer typeConfigId,
            HttpSession session,
            Model model
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }

        Drone drone = new Drone();
        drone.setId(id);
        drone.setDroneCode(droneCode);
        drone.setStatus(status);
        drone.setRemainingPower(remainingPower);
        drone.setTypeConfigId(typeConfigId);

        boolean success = adminService.updateDrone(drone);
        if (success) {
            session.setAttribute("successMsg", "无人机信息修改成功！");
        } else {
            session.setAttribute("errorMsg", "修改失败，请重试！");
        }
        // 重定向到列表页
        return "redirect:/admin/allDrones";
    }





    /**
     * AJAX获取无人机类型配置信息
     */
    @GetMapping("/api/getTypeConfig")
    @ResponseBody
    public Map<String, Object> getTypeConfig(@RequestParam("typeName") String typeName) {
        Map<String, Object> result = new HashMap<>();
        DroneTypeConfig config = droneTypeConfigService.findByTypeName(typeName);

        if (config != null) {
            result.put("code", 200);
            result.put("data", config);
        } else {
            result.put("code", 404);
            result.put("msg", "未找到该类型配置");
        }
        return result;
    }


    // ========== 天气信息管理 ==========

    /**
     * 查看所有天气信息
     */
    @GetMapping("/allWeathers")
    public String allWeathers(Model model, HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        List<Weather> weatherList = adminService.findAllWeathers();
        model.addAttribute("weathers", weatherList);

        // 新增：查询所有无人机类型用于展示
        List<String> droneTypes = adminService.findAllDroneTypes();
        model.addAttribute("droneTypes", droneTypes);

        return "admin/allWeathers";
    }

    /**
     * AJAX获取无人机类型详情
     */
    @GetMapping("/api/droneTypeInfo")
    @ResponseBody
    public Map<String, Object> getDroneTypeInfo() {
        Map<String, Object> result = new HashMap<>();
        List<String> types = adminService.findAllDroneTypes();

        List<Map<String, Object>> typeInfoList = new ArrayList<>();
        for (String type : types) {
            Map<String, Object> info = new HashMap<>();
            info.put("type", type);

            // 根据类型设置详细信息
            switch (type) {
                case "超近程轻型":
                    info.put("load", "1-5 kg");
                    info.put("distance", "0-10 km");
                    info.put("duration", "15-25 分");
                    info.put("speed", "40-60 km/h");
                    info.put("obstacle", "视觉 + 基础激光");
                    break;
                case "中近程标准":
                    info.put("load", "5-30 kg");
                    info.put("distance", "10-20 km");
                    info.put("duration", "25-40 分");
                    info.put("speed", "60-80 km/h");
                    info.put("obstacle", "三传感融合全向避障");
                    break;
                case "远程重载":
                    info.put("load", "30-80 kg");
                    info.put("distance", "20-40 km");
                    info.put("duration", "40-60 分");
                    info.put("speed", "70-90 km/h");
                    info.put("obstacle", "双雷达 + 远距离识别");
                    break;
                case "超远程应急":
                    info.put("load", "80-100 kg");
                    info.put("distance", "5-15 km");
                    info.put("duration", "20-35 分");
                    info.put("speed", "50-70 km/h");
                    info.put("obstacle", "冗余避障 + 降落伞+ADS-B");
                    break;
                default:
                    info.put("load", "-");
                    info.put("distance", "-");
                    info.put("duration", "-");
                    info.put("speed", "-");
                    info.put("obstacle", "-");
            }
            typeInfoList.add(info);
        }

        result.put("code", 200);
        result.put("data", typeInfoList);
        return result;
    }
    
    /**
     * AJAX获取天气数据（用于前端 JS 调用）
     */
    @GetMapping("/api/weatherData")
    @ResponseBody
    public Map<String, Object> getWeatherData() {
        logger.info("====== 开始获取天气数据 ======");
        Map<String, Object> result = new HashMap<>();
        try {
            logger.info("调用 adminService.findAllWeathers() 获取天气数据");
            List<Weather> weatherList = adminService.findAllWeathers();
            logger.info("成功获取 {} 条天气数据", weatherList.size());
            
            // 转换为前端需要的格式
            List<Map<String, Object>> formattedWeatherList = new ArrayList<>();
            for (Weather weather : weatherList) {
                logger.info("处理天气数据：区域={}, 天气={}, 温度={}, 风力={}", 
                           weather.getArea(), weather.getWeather(), 
                           weather.getTemperature(), weather.getWindLevel());
                
                Map<String, Object> weatherMap = new HashMap<>();
                weatherMap.put("area", weather.getArea());
                weatherMap.put("weather", weather.getWeather());
                weatherMap.put("windLevel", weather.getWindLevel());
                weatherMap.put("tips", weather.getTips());
                weatherMap.put("obstacleTips", weather.getObstacleTips());
                weatherMap.put("temperature", weather.getTemperature());
                weatherMap.put("humidity", weather.getHumidity());
                weatherMap.put("windDirection", weather.getWindDirection());
                
                // 判断是否可配送（使用工具类）
                boolean canDeliver = WeatherUtils.canDeliver(weather);
                weatherMap.put("canDeliver", canDeliver);
                
                formattedWeatherList.add(weatherMap);
            }
            
            result.put("code", 200);
            result.put("data", formattedWeatherList);
            logger.info("天气数据封装完成，返回 {} 条数据", formattedWeatherList.size());
        } catch (Exception e) {
            logger.error("获取天气数据失败：{}", e.getMessage(), e);
            result.put("code", 500);
            result.put("msg", "获取天气数据失败：" + e.getMessage());
        }
        logger.info("====== 天气数据获取完成 ======");
        return result;
    }
    
    /**
     * AJAX根据定位获取附近 10 公里天气
     */
    @GetMapping("/api/weatherByLocation")
    @ResponseBody
    public Map<String, Object> getWeatherByLocation(
            @RequestParam(value = "longitude", required = false) String longitude,
            @RequestParam(value = "latitude", required = false) String latitude) {
        
        Map<String, Object> result = new HashMap<>();
        try {
            // 如果没有提供经纬度，返回错误
            if (longitude == null || longitude.isEmpty() || latitude == null || latitude.isEmpty()) {
                result.put("code", 400);
                result.put("msg", "请提供经纬度信息");
                return result;
            }
            
            // 调用服务层获取天气
            Weather weather = amapWeatherService.getWeatherByLocation(longitude, latitude);
            
            if (weather != null) {
                Map<String, Object> weatherMap = new HashMap<>();
                weatherMap.put("area", weather.getArea());
                weatherMap.put("weather", weather.getWeather());
                weatherMap.put("windLevel", weather.getWindLevel());
                weatherMap.put("tips", weather.getTips());
                weatherMap.put("obstacleTips", weather.getObstacleTips());
                weatherMap.put("temperature", weather.getTemperature());
                weatherMap.put("humidity", weather.getHumidity());
                weatherMap.put("windDirection", weather.getWindDirection());
                
                // 判断是否可配送（使用工具类）
                boolean canDeliver = WeatherUtils.canDeliver(weather);
                weatherMap.put("canDeliver", canDeliver);
                
                result.put("code", 200);
                result.put("data", weatherMap);
            } else {
                result.put("code", 404);
                result.put("msg", "未找到该位置的天气信息");
            }
        } catch (Exception e) {
            result.put("code", 500);
            result.put("msg", "获取定位天气失败：" + e.getMessage());
        }
        return result;
    }
    
    /**
     * AJAX根据城市名查询天气
     */
    @GetMapping("/api/weatherBatch")
    @ResponseBody
    public Map<String, Object> getWeatherBatch(@RequestParam("districts") String districtsJson) {
        logger.info("====== 批量天气查询请求 ======");
        Map<String, Object> result = new HashMap<>();
        try {
            if (districtsJson == null || districtsJson.trim().isEmpty()) {
                result.put("code", 400);
                result.put("msg", "请提供区县信息");
                return result;
            }
            
            // 解码 JSON: [{"adcode":"610402","name":"秦都区"}, ...]
            String decoded = java.net.URLDecoder.decode(districtsJson, "UTF-8");
            org.json.JSONArray districtsArray = new org.json.JSONArray(decoded);
            
            List<Map<String, Object>> weatherList = new ArrayList<>();
            
            for (int i = 0; i < districtsArray.length(); i++) {
                try {
                    org.json.JSONObject d = districtsArray.getJSONObject(i);
                    String adcode = d.getString("adcode");
                    String name = d.getString("name");
                    
                    logger.info("📍 查询 {} ({}) 的天气...", name, adcode);
                    
                    // 使用新增的 getWeatherByAdcode 方法
                    Weather weather = amapWeatherService.getWeatherByAdcode(adcode, name);
                    
                    if (weather != null) {
                        Map<String, Object> weatherMap = new HashMap<>();
                        weatherMap.put("area", weather.getArea());
                        weatherMap.put("weather", weather.getWeather());
                        weatherMap.put("windLevel", weather.getWindLevel());
                        weatherMap.put("tips", weather.getTips());
                        weatherMap.put("obstacleTips", weather.getObstacleTips());
                        weatherMap.put("temperature", weather.getTemperature());
                        weatherMap.put("humidity", weather.getHumidity());
                        weatherMap.put("windDirection", weather.getWindDirection());
                        
                        // 判断是否可配送（使用工具类）
                        boolean canDeliver = WeatherUtils.canDeliver(weather);
                        weatherMap.put("canDeliver", canDeliver);
                        
                        weatherList.add(weatherMap);
                        logger.info("✅ {} 天气查询成功: {}", name, weather.getWeather());
                    } else {
                        logger.warn("⚠️ {} ({}) 天气查询返回 null，跳过", name, adcode);
                    }
                    
                    // 每个请求间隔 200ms 避免限流
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    logger.error("查询区县天气失败", e);
                }
            }
            
            result.put("code", 200);
            result.put("data", weatherList);
            logger.info("批量天气查询完成，共 {} 条数据", weatherList.size());
        } catch (Exception e) {
            logger.error("批量天气查询异常", e);
            result.put("code", 500);
            result.put("msg", "批量查询失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * AJAX根据城市名查询天气（简化版）
     */
    @GetMapping("/api/weatherByCity")
    @ResponseBody
    public Map<String, Object> getWeatherByCity(@RequestParam("city") String city) {
        logger.info("====== 接收到城市天气查询请求：{} ======", city);
        Map<String, Object> result = new HashMap<>();
        try {
            if (city == null || city.trim().isEmpty()) {
                result.put("code", 400);
                result.put("msg", "请输入城市名称");
                return result;
            }
            
            logger.info("调用 service 查询城市天气：{}", city);
            Weather weather = amapWeatherService.getWeatherByCity(city.trim());
            logger.info("Service 返回天气数据：{}", weather);
            
            if (weather != null) {
                Map<String, Object> weatherMap = new HashMap<>();
                weatherMap.put("area", weather.getArea());
                weatherMap.put("weather", weather.getWeather());
                weatherMap.put("windLevel", weather.getWindLevel());
                weatherMap.put("tips", weather.getTips());
                weatherMap.put("obstacleTips", weather.getObstacleTips());
                weatherMap.put("temperature", weather.getTemperature());
                weatherMap.put("humidity", weather.getHumidity());
                weatherMap.put("windDirection", weather.getWindDirection());
                
                // 判断是否可配送（使用工具类）
                boolean canDeliver = WeatherUtils.canDeliver(weather);
                weatherMap.put("canDeliver", canDeliver);
                
                logger.info("天气数据封装完成：{}", weatherMap);
                result.put("code", 200);
                result.put("data", weatherMap);
            } else {
                result.put("code", 404);
                result.put("msg", "未找到该城市的天气信息");
            }
        } catch (Exception e) {
            logger.error("查询城市天气异常：{}", e.getMessage(), e);
            result.put("code", 500);
            result.put("msg", "查询城市天气失败：" + e.getMessage());
        }
        logger.info("====== 返回结果：{} ======", result);
        return result;
    }

    /**
     * 跳转到管理员语音控制页面
     */
    @GetMapping("/voiceControl")
    public String toVoiceControl(HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null || !SystemConstants.ROLE_ADMIN.equals(loginUser.getRoleId())) {
            return "redirect:/login";
        }
        return "admin/voiceControl";
    }
    
    // ========== 无人机实时位置与轨迹 API ==========
    
    /**
     * AJAX获取所有无人机的最新位置（用于首页地图）
     */
    @GetMapping("/api/allDronePositions")
    @ResponseBody
    public Map<String, Object> getAllDronePositions() {
        Map<String, Object> result = new HashMap<>();
        try {
            List<Drone> drones = adminService.findAllDrones();
            List<Map<String, Object>> positions = new ArrayList<>();
            
            for (Drone drone : drones) {
                Map<String, Object> pos = new HashMap<>();
                pos.put("id", drone.getId());
                pos.put("droneCode", drone.getDroneCode());
                pos.put("longitude", drone.getCurrentLongitude());
                pos.put("latitude", drone.getCurrentLatitude());
                pos.put("address", drone.getCurrentAddress());
                pos.put("status", drone.getStatus());
                pos.put("updateTime", drone.getUpdateTime());
                positions.add(pos);
            }
            
            result.put("success", true);
            result.put("data", positions);
        } catch (Exception e) {
            logger.error("获取无人机位置失败", e);
            result.put("success", false);
            result.put("message", "获取位置失败：" + e.getMessage());
        }
        return result;
    }
    
    /**
     * AJAX获取指定无人机的最新位置（用于轨迹监控）
     */
    @GetMapping("/api/dronePosition/{droneId}")
    @ResponseBody
    public Map<String, Object> getDronePosition(@PathVariable("droneId") Integer droneId) {
        Map<String, Object> result = new HashMap<>();
        try {
            logger.info("📍 获取无人机 {} 的位置", droneId);
            
            // 查询无人机信息
            List<Drone> drones = adminService.findAllDrones();
            Drone drone = drones.stream()
                    .filter(d -> d.getId().equals(droneId))
                    .findFirst()
                    .orElse(null);
            
            if (drone != null) {
                Map<String, Object> position = new HashMap<>();
                position.put("id", drone.getId());
                position.put("droneCode", drone.getDroneCode());
                position.put("longitude", drone.getCurrentLongitude());
                position.put("latitude", drone.getCurrentLatitude());
                position.put("address", drone.getCurrentAddress());
                position.put("status", drone.getStatus());
                position.put("updateTime", drone.getUpdateTime());
                
                result.put("success", true);
                result.put("data", position);
                logger.info("✅ 无人机 {} 位置获取成功: [{}, {}]", droneId, drone.getCurrentLongitude(), drone.getCurrentLatitude());
            } else {
                result.put("success", false);
                result.put("message", "未找到该无人机");
                logger.warn("⚠️ 未找到无人机 {}", droneId);
            }
        } catch (Exception e) {
            logger.error("获取无人机位置失败", e);
            result.put("success", false);
            result.put("message", "获取位置失败：" + e.getMessage());
        }
        return result;
    }
    
    /**
     * 获取指定无人机的历史轨迹
     * @param droneId 无人机 ID
     * @param limit 返回记录数限制，默认 100 条
     * @return 轨迹数据列表
     */
    @GetMapping("/api/droneTrace/{droneId}")
    @ResponseBody
    public Map<String, Object> getDroneTrace(
            @PathVariable("droneId") Integer droneId,
            @RequestParam(value = "limit", required = false, defaultValue = "100") Integer limit
    ) {
        Map<String, Object> result = new HashMap<>();
        try {
            // 注意：此功能需要执行数据库迁移脚本 database_migration_add_drone_trace.sql
            // 并注入 DroneLocationTraceMapper 后才能使用
            logger.warn("无人机轨迹查询功能尚未完全实现，请先执行数据库迁移脚本");
            
            result.put("success", true);
            result.put("data", new ArrayList<>()); // 临时返回空列表
            result.put("message", "功能开发中，请先执行数据库迁移脚本 database_migration_add_drone_trace.sql");
        } catch (Exception e) {
            logger.error("获取无人机轨迹失败", e);
            result.put("success", false);
            result.put("message", "获取轨迹失败：" + e.getMessage());
        }
        return result;
    }

}

