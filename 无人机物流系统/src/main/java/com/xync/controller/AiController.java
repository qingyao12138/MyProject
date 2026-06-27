package com.xync.controller;

import com.xync.pojo.Drone;
import com.xync.pojo.DroneOperation;
import com.xync.pojo.User;
import com.xync.pojo.VoiceCommand;
import com.xync.service.DroneOperationService;
import com.xync.service.VoiceCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/ai")
public class AiController {

    private static final Logger logger = LoggerFactory.getLogger(AiController.class);

    @Autowired
    private VoiceCommandService voiceCommandService;
    @Autowired
    private DroneOperationService droneOperationService;
    /**
     * 上传音频并执行语音指令
     */
    @PostMapping("/voice/command")
    @ResponseBody
    public Map<String, Object> voiceCommand(
            @RequestParam("audio") MultipartFile audioFile,
            HttpSession session) {

        Map<String, Object> result = new HashMap<>();

        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            if (audioFile.isEmpty()) {
                result.put("success", false);
                result.put("message", "音频文件不能为空");
                return result;
            }

            // 将音频文件转换为 base64
            String audioBase64 = java.util.Base64.getEncoder()
                    .encodeToString(audioFile.getBytes());

            // 处理语音指令
            String recognizedText = voiceCommandService.processVoiceCommand(
                    loginUser.getId(),
                    audioBase64
            );

            result.put("success", true);
            result.put("message", recognizedText);
            result.put("feedback", recognizedText);
            result.put("recognizedText", recognizedText);

        } catch (Exception e) {
            logger.error("语音控制失败", e);
            result.put("success", false);
            result.put("message", "语音控制失败：" + e.getMessage());
        }

        return result;
    }

    /**
     * 文字指令输入（备用方案）
     */
    @PostMapping("/voice/text")
    @ResponseBody
    public Map<String, Object> textCommand(
            @RequestParam("commandText") String commandText,
            @RequestParam(value = "droneId", required = false) Integer droneId,
            HttpSession session) {

        Map<String, Object> result = new HashMap<>();

        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            // 如果传递了 droneId，则使用带 droneId 的方法
            String executeResult;
            if (droneId != null) {
                executeResult = voiceCommandService.executeCommandWithDrone(commandText, loginUser.getId(), droneId);
            } else {
                executeResult = voiceCommandService.executeCommand(commandText);
            }

            result.put("success", true);
            result.put("message", executeResult);

        } catch (Exception e) {
            logger.error("文字指令执行失败", e);
            result.put("success", false);
            result.put("message", "指令执行失败：" + e.getMessage());
        }

        return result;
    }
    /**
     * 获取可用无人机列表
     */
    @GetMapping("/drones")
    @ResponseBody
    public Map<String, Object> getAvailableDrones(HttpSession session) {
        Map<String, Object> result = new HashMap<>();

        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            // 根据用户角色返回不同的无人机列表
            List<Drone> drones;
            if (loginUser.getRoleId() == 2) {
                // 管理员：显示所有忙碌的无人机
                drones = voiceCommandService.getAvailableDrones();
            } else {
                // 普通用户：只显示分配给该用户且忙碌的无人机
                drones = voiceCommandService.getUserAvailableDrones(loginUser.getId());
            }
            result.put("success", true);
            result.put("data", drones);
        } catch (Exception e) {
            logger.error("获取无人机列表失败", e);
            result.put("success", false);
            result.put("message", "获取失败：" + e.getMessage());
        }

        return result;
    }

    /**
     * 获取语音指令历史
     */
    @GetMapping("/voice/history")
    @ResponseBody
    public Map<String, Object> getVoiceHistory(HttpSession session) {
        Map<String, Object> result = new HashMap<>();

        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            List<VoiceCommand> commands = voiceCommandService.getUserCommands(loginUser.getId());
            result.put("success", true);
            result.put("data", commands);
        } catch (Exception e) {
            logger.error("获取语音指令历史失败", e);
            result.put("success", false);
            result.put("message", "获取失败：" + e.getMessage());
        }

        return result;
    }

    /**
     * 获取无人机操作历史
     */
    @GetMapping("/drone/operations")
    @ResponseBody
    public Map<String, Object> getDroneOperations(
            @RequestParam(value = "droneId", required = false) Integer droneId,
            HttpSession session) {
        Map<String, Object> result = new HashMap<>();

        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        try {
            List<DroneOperation> operations;
            if (droneId != null) {
                // 查询指定无人机的操作历史
                operations = droneOperationService.getDroneOperations(droneId);
            } else {
                // 查询当前用户的所有操作历史
                operations = droneOperationService.getUserOperations(loginUser.getId());
            }

            result.put("success", true);
            result.put("data", operations);
            logger.info("返回无人机操作历史，共 {} 条记录", operations.size());
        } catch (Exception e) {
            logger.error("获取无人机操作历史失败", e);
            result.put("success", false);
            result.put("message", "获取失败：" + e.getMessage());
        }

        return result;
    }


}
