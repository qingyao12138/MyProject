package com.xync.service.impl;

import com.xync.constant.SystemConstants;
import com.xync.mapper.DroneMapper;
import com.xync.mapper.DroneOperationMapper;
import com.xync.mapper.VoiceCommandMapper;
import com.xync.pojo.Drone;
import com.xync.pojo.DroneOperation;
import com.xync.pojo.VoiceCommand;
import com.xync.service.DroneOperationService;
import com.xync.service.VoiceCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class VoiceCommandServiceImpl implements VoiceCommandService {

    private static final Logger logger = LoggerFactory.getLogger(VoiceCommandServiceImpl.class);

    @Autowired
    private VoiceCommandMapper voiceCommandMapper;
    
    @Autowired
    private DroneOperationService droneOperationService;
    
    @Autowired
    private DroneMapper droneMapper;
    
    @Autowired
    private DroneOperationMapper droneOperationMapper;

    /**
     * 语音指令关键词映射
     */
    private static final Map<String, String> COMMAND_MAPPING = new HashMap<>();
    private static final Map<String, String> OPERATION_NAMES = new HashMap<>();

    static {
        COMMAND_MAPPING.put("起飞", "takeoff");
        COMMAND_MAPPING.put("降落", "land");
        COMMAND_MAPPING.put("悬停", "hover");
        COMMAND_MAPPING.put("前进", "move_forward");
        COMMAND_MAPPING.put("后退", "move_backward");
        COMMAND_MAPPING.put("左转", "turn_left");
        COMMAND_MAPPING.put("右转", "turn_right");
        COMMAND_MAPPING.put("上升", "move_up");
        COMMAND_MAPPING.put("下降", "move_down");
        COMMAND_MAPPING.put("返航", "return_home");
        COMMAND_MAPPING.put("拍照", "take_photo");
        COMMAND_MAPPING.put("录像", "start_record");
        COMMAND_MAPPING.put("停止录像", "stop_record");

        OPERATION_NAMES.put("takeoff", "起飞");
        OPERATION_NAMES.put("land", "降落");
        OPERATION_NAMES.put("hover", "悬停");
        OPERATION_NAMES.put("move_forward", "前进");
        OPERATION_NAMES.put("move_backward", "后退");
        OPERATION_NAMES.put("turn_left", "左转");
        OPERATION_NAMES.put("turn_right", "右转");
        OPERATION_NAMES.put("move_up", "上升");
        OPERATION_NAMES.put("move_down", "下降");
        OPERATION_NAMES.put("return_home", "返航");
        OPERATION_NAMES.put("take_photo", "拍照");
        OPERATION_NAMES.put("start_record", "录像");
        OPERATION_NAMES.put("stop_record", "停止录像");
    }

    @Override
    @Transactional
    public String processVoiceCommand(Integer userId, String audioData) {
        try {
            // 1. 调用语音识别 API（这里以讯飞为例，实际需替换为你的 API）
            String recognizedText = recognizeVoice(audioData);

            if (recognizedText == null || recognizedText.trim().isEmpty()) {
                return "语音识别失败，请重新尝试";
            }

            // 2. 创建语音指令记录
            VoiceCommand voiceCommand = new VoiceCommand();
            voiceCommand.setUserId(userId);
            voiceCommand.setCommandText(recognizedText);
            voiceCommand.setExecuteStatus(SystemConstants.COMMAND_STATUS_PENDING); // 待执行
            voiceCommand.setCreateTime(LocalDateTime.now());

            voiceCommandMapper.insert(voiceCommand);

            // 3. 执行指令
            String executeResult = executeCommand(recognizedText, userId, voiceCommand.getId());

            // 4. 更新执行状态
            voiceCommand.setExecuteStatus(SystemConstants.COMMAND_STATUS_COMPLETED); // 已完成
            voiceCommand.setExecuteResult(executeResult);
            voiceCommand.setExecuteTime(LocalDateTime.now());
            voiceCommandMapper.update(voiceCommand);

            // 5. 生成语音反馈（调用 TTS API）
            String feedbackText = generateFeedback(recognizedText, executeResult);

            logger.info("语音指令处理成功：{} -> {}", recognizedText, executeResult);

            // 返回识别的文字，这样前端可以显示
            return recognizedText;

        } catch (Exception e) {
            logger.error("语音指令处理失败", e);
            return "指令执行失败，请稍后重试";
        }
    }

    @Override
    public String executeCommand(String commandText) {
        return executeCommand(commandText, null, null);
    }

    /**
     * 执行指令并记录无人机操作
     */
    public String executeCommand(String commandText, Integer userId, Integer voiceCommandId) {
        return executeCommandWithDrone(commandText, userId, 1); // 默认无人机 ID 为 1
    }

    /**
     * 执行指令并记录指定无人机的操作
     */
    public String executeCommandWithDrone(String commandText, Integer userId, Integer droneId) {
        // 提取指令关键词
        String action = extractAction(commandText);

        if (action == null) {
            return "未识别到有效指令";
        }

        String actionCode = COMMAND_MAPPING.get(action);
        if (actionCode == null) {
            return "不支持的指令：" + action;
        }

        String operationName = OPERATION_NAMES.get(actionCode);
        
        // 如果是拍照操作，预先生成 AI 图片 URL（使用临时 ID）
        String imageUrl = null;
        String aiResponse = "AI 指令：" + commandText;
        if ("take_photo".equals(actionCode)) {
            // 使用当前时间戳作为种子生成固定 URL
            int seed = Math.abs(commandText.hashCode()) % 10000;
            imageUrl = "https://picsum.photos/600/400?random=" + seed;
            aiResponse = "AI 指令：拍照，已生成俯拍图";
            logger.info("拍照操作，生成 AI 图片 URL: {}", imageUrl);
        }

        // 记录无人机操作到数据库
        DroneOperation operation = null;
        if (userId != null) {
            operation = droneOperationService.recordOperation(
                droneId,
                userId,
                actionCode,
                operationName,
                commandText,
                aiResponse
            );
            
            // 如果有图片 URL，立即更新到数据库
            if (imageUrl != null && operation != null && operation.getId() != null) {
                try {
                    droneOperationMapper.updateImageUrl(operation.getId(), imageUrl);
                    logger.info("拍照操作，已保存固定图片 URL 到数据库，ID={}, URL={}", operation.getId(), imageUrl);
                } catch (Exception e) {
                    logger.error("保存图片 URL 失败", e);
                }
            }
        }

        // 模拟执行无人机指令
        String executeResult = executeDroneAction(actionCode);
        
        // 更新操作状态
        if (operation != null) {
            droneOperationService.updateOperationStatus(operation.getId(), "2", executeResult);
        }

        return executeResult;
    }
    
    /**
     * 生成 AI 俯拍图片 URL（使用操作 ID 作为种子，保证每次相同）
     */
    private String generateAerialPhotoUrl(Integer operationId) {
        // 使用操作 ID 作为种子，确保同一操作的图片永远不变
        int seed = operationId != null ? operationId : (int)(Math.random() * 10000);
        return "https://picsum.photos/600/400?random=" + seed;
    }

    @Override
    public List<VoiceCommand> getUserCommands(Integer userId) {
        return voiceCommandMapper.selectByUserId(userId);
    }

    @Override
    public VoiceCommand getCommandById(Integer id) {
        return voiceCommandMapper.selectById(id);
    }

    @Override
    public List<Drone> getAvailableDrones() {
        try {
            // 从数据库查询忙碌的无人机（状态为 1）
            return droneMapper.selectBusyDrones();
        } catch (Exception e) {
            logger.error("获取忙碌无人机失败", e);
            return null;
        }
    }

    @Override
    public List<Drone> getUserAvailableDrones(Integer userId) {
        try {
            // 查询分配给该用户且状态为忙碌的无人机
            // 通过 waybill 表关联，查询该用户正在运送中的运单所分配的无人机
            List<Drone> userDrones = droneMapper.selectUserBusyDrones(userId);
            logger.info("用户 {} 可操作的无人机共 {} 架", userId, userDrones != null ? userDrones.size() : 0);
            return userDrones;
        } catch (Exception e) {
            logger.error("获取用户可用无人机失败", e);
            return null;
        }
    }

    /**
     * 语音识别（模拟实现，需替换为真实 API）
     * @param audioData 音频数据
     * @return 识别后的文本
     * @todo 待接入：讯飞语音识别 API 或其他 ASR 服务
     */
    private String recognizeVoice(String audioData) {
        // TODO: 接入讯飞语音识别 API
        // 这里简单模拟返回
        logger.info("调用语音识别 API，音频数据长度：{}", audioData.length());

        // 模拟识别结果 - 根据音频数据的特征返回不同的指令
        int audioHash = audioData.hashCode();
        String[] commands = {"起飞", "降落", "前进", "后退", "左转", "右转", "上升", "下降", "返航", "悬停"};

        // 使用音频数据的哈希值来模拟不同的识别结果
        int index = Math.abs(audioHash) % commands.length;
        String simulatedResult = commands[index];

        logger.info("模拟语音识别结果：{}", simulatedResult);
        return simulatedResult;
    }

    /**
     * 提取指令中的动作关键词
     */
    private String extractAction(String commandText) {
        if (commandText == null) {
            return null;
        }

        for (String action : COMMAND_MAPPING.keySet()) {
            if (commandText.contains(action)) {
                return action;
            }
        }

        return null;
    }

    /**
     * 执行无人机动作（模拟实现）
     * @param actionCode 动作代码
     * @return 执行结果描述
     * @todo 待接入：DJI SDK 或其他无人机控制 SDK
     */
    private String executeDroneAction(String actionCode) {
        // TODO: 接入 DJI SDK 或其他无人机 SDK
        logger.info("执行无人机动作：{}", actionCode);

        Map<String, String> resultMessages = new HashMap<>();
        resultMessages.put("takeoff", "已成功起飞，当前高度 5 米");
        resultMessages.put("land", "已成功降落");
        resultMessages.put("hover", "已悬停");
        resultMessages.put("move_forward", "正在前进");
        resultMessages.put("move_backward", "正在后退");
        resultMessages.put("turn_left", "正在左转");
        resultMessages.put("turn_right", "正在右转");
        resultMessages.put("move_up", "正在上升");
        resultMessages.put("move_down", "正在下降");
        resultMessages.put("return_home", "正在返航");
        resultMessages.put("take_photo", "已拍照");
        resultMessages.put("start_record", "已开始录像");
        resultMessages.put("stop_record", "已停止录像");

        return resultMessages.getOrDefault(actionCode, "指令执行完成");
    }

    /**
     * 生成语音反馈文本
     * @param command 原始指令
     * @param result 执行结果
     * @return 反馈文本
     * @todo 待接入：TTS（Text-to-Speech）API 生成语音
     */
    private String generateFeedback(String command, String result) {
        // TODO: 接入 TTS（Text-to-Speech）API 生成语音
        return result;
    }
}
