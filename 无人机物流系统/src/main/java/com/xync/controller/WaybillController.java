// com.xync.controller.WaybillController
package com.xync.controller;

import com.xync.pojo.Drone;
import com.xync.pojo.User;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillTrace;
import com.xync.service.WaybillService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Controller
@RequestMapping("/user")
public class WaybillController {

    @Autowired
    private WaybillService waybillService;

    // 1. 跳转到提交运单页面
    @GetMapping("/toSubmitWaybill")
    public String toSubmitWaybill(Model model) {
        // 查询所有无人机类型供用户选择
        List<String> droneTypes = waybillService.findAllDroneTypes();
        model.addAttribute("droneTypes", droneTypes);
        return "user/submitWaybill";
    }
    // 跳转到无人机类型介绍页面
    @GetMapping("/droneTypes")
    public String droneTypes(HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        return "user/droneTypes";
    }

    // 2. 提交运单
    @PostMapping("/submitWaybill")
    public String submitWaybill(
            @RequestParam("goodsName") String goodsName,
            @RequestParam("goodsWeight") BigDecimal goodsWeight,
            @RequestParam("startAddress") String startAddress,
            @RequestParam("endAddress") String endAddress,
            @RequestParam("estimatedPrice") BigDecimal estimatedPrice,
            @RequestParam(value = "isUrgent", required = false, defaultValue = "0") Integer isUrgent,
            HttpSession session,
            Model model
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        Waybill waybill = new Waybill();
        waybill.setGoodsName(goodsName);
        waybill.setGoodsWeight(goodsWeight);
        waybill.setStartAddress(startAddress);
        waybill.setEndAddress(endAddress);
        waybill.setEstimatedPrice(estimatedPrice);
        waybill.setIsUrgent(isUrgent);
        boolean success = waybillService.submitWaybill(waybill, loginUser.getId());
        if (success) {
            session.setAttribute("successMsg", "运单提交成功，等待管理员审核！");
            return "redirect:/user/myWaybills";
        } else {
            model.addAttribute("msg", "运单提交失败，请重试！");
            return "user/submitWaybill";
        }
    }

    // ========== 3. 【核心修复】集成搜索功能的我的运单列表 ==========
    @GetMapping("/myWaybills")
    public String myWaybills(
            @RequestParam(required = false) String waybillCode,
            @RequestParam(required = false) String goodsName,
            @RequestParam(required = false) Integer status,
            HttpSession session,
            Model model
    ) {
        // 1. 登录校验
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }

        // 2. 处理提示信息
        String successMsg = (String) session.getAttribute("successMsg");
        if (successMsg != null) {
            model.addAttribute("successMsg", successMsg);
            session.removeAttribute("successMsg");
        }
        String errorMsg = (String) session.getAttribute("errorMsg");
        if (errorMsg != null) {
            model.addAttribute("msg", errorMsg);
            session.removeAttribute("errorMsg");
        }

        // 3. 条件查询运单（空条件自动查全部）
        List<Waybill> waybills = waybillService.listByCondition(waybillCode, goodsName, status, loginUser.getId());

        // 4. 为每个运单绑定物流轨迹
        Map<Integer, List<WaybillTrace>> traceMap = new HashMap<>();
        for (Waybill w : waybills) {
            traceMap.put(w.getId(), waybillService.getWaybillTraces(w.getId()));
        }

        // 5. 数据回显
        model.addAttribute("waybills", waybills);
        model.addAttribute("traceMap", traceMap);
        // 回显搜索条件（JSP用${param.xxx}获取）
        return "user/myWaybills";
    }

    // 4. 运单详情
    @GetMapping("/waybillDetail/{id}")
    public String waybillDetail(@PathVariable("id") Integer id, Model model) {
        Waybill waybill = waybillService.getWaybillDetail(id);
        model.addAttribute("waybill", waybill);
        return "user/waybillDetail";
    }

    // 5. 取消运单
    @GetMapping("/cancelWaybill/{id}")
    public String cancelWaybill(@PathVariable("id") Integer id, HttpSession session, Model model) {
        User loginUser = (User) session.getAttribute("loginUser");
        boolean success = waybillService.cancelWaybill(id, loginUser.getId());
        if (success) {
            session.setAttribute("successMsg", "运单已取消！");
        } else {
            session.setAttribute("errorMsg", "运单无法取消，可能状态不允许或无权操作！");
        }
        return "redirect:/user/myWaybills";
    }

    // 6. 删除已取消运单
    @GetMapping("/deleteWaybill/{id}")
    public String deleteWaybill(
            @PathVariable("id") Integer id,
            HttpSession session,
            Model model
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        boolean success = waybillService.deleteWaybill(id, loginUser.getId());
        if (success) {
            model.addAttribute("successMsg", "已取消运单删除成功！");
        } else {
            model.addAttribute("msg", "删除失败：仅可删除自己的已取消运单！");
        }
        return "redirect:/user/myWaybills";
    }
    // ========== 新增：7. 轨迹详情页接口（核心） ==========
    @GetMapping("/traceDetail/{id}")
    public String traceDetail(
            @PathVariable("id") Integer id,
            HttpSession session,
            Model model
    ) {
        // 1. 登录校验
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }

        // 2. 查询运单信息（校验归属权）
        Waybill waybill = waybillService.getWaybillDetail(id);
        if (waybill == null || !waybill.getUserId().equals(loginUser.getId())) {
            session.setAttribute("ErrorMsg", "运单不存在或无访问权限！");
            return "redirect:/user/myWaybills";
        }
        model.addAttribute("waybill", waybill);

        // 3. 查询运单轨迹列表
        List<WaybillTrace> traceList = waybillService.getWaybillTraces(id);
        model.addAttribute("traceList", traceList);

        // 4. 查询无人机信息
        String droneName = "未分配无人机";
        if (waybill.getDroneId() != null) {
            Drone drone = waybillService.getDroneById(waybill.getDroneId());
            if (drone != null) {
                droneName = drone.getDroneCode();
            }
        }
        model.addAttribute("droneName", droneName);

        // 5. 生成模拟无人机实时数据（核心：匹配你的页面需求）
        Random random = new Random();
        int remainingTime = random.nextInt(30) + 10; // 10-40 分钟随机
        String currentPosition = "陕西省西安市" + (random.nextInt(10) + 1) + "号区域"; // 模拟位置
        double remainingDistance = random.nextDouble() * 5 + 1; // 1-6km 随机

        // 6. 绑定模拟数据到页面
        model.addAttribute("remainingTime", remainingTime);
        model.addAttribute("currentPosition", currentPosition);
        model.addAttribute("remainingDistance", String.format("%.2f", remainingDistance));

        // 7. 返回轨迹详情页（对应 WEB-INF/views/user/traceDetail.jsp）
        return "user/traceDetail";
    }
    // 8. 价格计算接口
    @PostMapping("/calculatePrice")
    @ResponseBody
    public Map<String, Object> calculatePrice(
            @RequestParam("goodsWeight") BigDecimal goodsWeight,
            @RequestParam("distance") BigDecimal distance) {

        Map<String, Object> result = new HashMap<>();
        try {
            // 调用 Service 计算价格
            BigDecimal estimatedPrice = waybillService.calculateEstimatedPrice(goodsWeight, distance);
            result.put("success", true);
            result.put("estimatedPrice", estimatedPrice);
        } catch (Exception e) {
            result.put("success", false);
            result.put("msg", "价格计算失败：" + e.getMessage());
        }
        return result;
    }

}


