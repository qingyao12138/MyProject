package com.xync.service;

import com.xync.pojo.Drone;
import com.xync.pojo.VoiceCommand;
import java.util.List;

public interface VoiceCommandService {

    /**
     * 处理语音指令
     * @param userId 用户 ID
     * @param audioData 音频数据（base64）
     * @return 执行结果
     */
    String processVoiceCommand(Integer userId, String audioData);

    /**
     * 将文字指令转换为无人机操作
     * @param commandText 文字指令
     * @return 操作结果
     */
    String executeCommand(String commandText);

    /**
     * 将文字指令转换为指定无人机的操作
     * @param commandText 文字指令
     * @param userId 用户 ID
     * @param droneId 无人机 ID
     * @return 操作结果
     */
    String executeCommandWithDrone(String commandText, Integer userId, Integer droneId);

    /**
     * 查询用户的语音指令历史
     */
    List<VoiceCommand> getUserCommands(Integer userId);

    /**
     * 根据 ID 查询语音指令
     */
    VoiceCommand getCommandById(Integer id);

    /**
     * 获取可用无人机列表
     */
    List<Drone> getAvailableDrones();

    /**
     * 获取用户可用的无人机列表（分配给该用户且状态为忙碌的无人机）
     * @param userId 用户 ID
     * @return 无人机列表
     */
    List<Drone> getUserAvailableDrones(Integer userId);

}
