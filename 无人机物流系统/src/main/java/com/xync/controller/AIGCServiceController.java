package com.xync.controller;

import com.xync.pojo.User;
import com.xync.service.AIGCService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.Map;

@Controller
@RequestMapping("/ai")
public class AIGCServiceController {

    private static final Logger logger = LoggerFactory.getLogger(AIGCServiceController.class);

    @Autowired
    private AIGCService aigcService;

    /**
     * 跳转到智能客服页面
     */
    @GetMapping("/customer-service")
    public String toCustomerService(HttpSession session, Model model) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        return "user/aiCustomerService";
    }

    /**
     * 跳转到 AI 推荐页面
     */
    @GetMapping("/recommendation")
    public String toRecommendation(HttpSession session, Model model) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        return "user/aiRecommendation";
    }

    /**
     * 智能客服聊天接口
     */
    @PostMapping("/chat")
    @ResponseBody
    public Map<String, Object> chat(
            @RequestParam("question") String question,
            @RequestParam(value = "waybillId", required = false) Integer waybillId,
            HttpSession session) {

        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");

        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            logger.info("=== AI 聊天请求 ===");
            logger.info("用户 ID: {}, 运单 ID: {}, 问题：{}", loginUser.getId(), waybillId, question);
            
            String answer = aigcService.chatWithAI(question, loginUser.getId(), waybillId);
            result.put("success", true);
            result.put("answer", answer);
            
            logger.info("AI 回复：{}", answer);
        } catch (Exception e) {
            logger.error("AI 聊天失败", e);
            result.put("success", false);
            result.put("message", "AI 回复失败：" + e.getMessage());
        }

        return result;
    }

    /**
     * 根据运单号查询运单（供 AI 客服使用）
     */
    @GetMapping("/waybill/search")
    @ResponseBody
    public Map<String, Object> searchWaybillByCode(
            @RequestParam("code") String waybillCode,
            HttpSession session) {
        
        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");
        
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }
        
        try {
            // 查询运单号匹配的运单（需要同时匹配用户 ID，防止越权）
            java.util.List<com.xync.pojo.Waybill> waybills = 
                aigcService.searchWaybillByCode(waybillCode, loginUser.getId());
            
            if (waybills != null && !waybills.isEmpty()) {
                result.put("success", true);
                result.put("data", waybills.get(0));
            } else {
                result.put("success", false);
                result.put("message", "未找到该运单");
            }
        } catch (Exception e) {
            logger.error("查询运单失败", e);
            result.put("success", false);
            result.put("message", "查询失败：" + e.getMessage());
        }
        
        return result;
    }

    /**
     * 智能推荐无人机
     */
    @PostMapping("/recommend-drone")
    @ResponseBody
    public Map<String, Object> recommendDrone(
            @RequestParam("weight") Double weight,
            @RequestParam("startAddress") String startAddress,
            @RequestParam("endAddress") String endAddress,
            HttpSession session) {

        Map<String, Object> result = new HashMap<>();

        try {
            String recommendation = aigcService.recommendDroneType(
                    java.math.BigDecimal.valueOf(weight),
                    startAddress,
                    endAddress
            );
            result.put("success", true);
            result.put("recommendation", recommendation);
        } catch (Exception e) {
            logger.error("推荐失败", e);
            result.put("success", false);
            result.put("message", "推荐失败：" + e.getMessage());
        }

        return result;
    }

    /**
     * 生成 AI 报告
     */
    @PostMapping("/generate-report")
    @ResponseBody
    public Map<String, Object> generateReport(
            @RequestParam("type") String type,
            @RequestParam("dateRange") String dateRange,
            HttpSession session) {

        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");

        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            String report = aigcService.generateReport(loginUser.getId(), type, dateRange);
            result.put("success", true);
            result.put("report", report);
        } catch (Exception e) {
            logger.error("报告生成失败", e);
            result.put("success", false);
            result.put("message", "生成失败：" + e.getMessage());
        }

        return result;
    }
}
