package com.xync.websocket;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.xync.pojo.Drone;
import com.xync.pojo.DroneLocationTrace;
import com.xync.service.DroneOperationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.websocket.*;
import javax.websocket.server.PathParam;
import javax.websocket.server.ServerEndpoint;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无人机位置实时推送 WebSocket 服务端点
 * 
 * 功能说明：
 * 1. 接收移动端/前端上报的无人机实时位置数据
 * 2. 更新数据库中的无人机当前位置
 * 3. 保存历史轨迹记录到 drone_location_trace 表
 * 4. 支持向指定用户或所有在线用户广播位置信息
 * 
 * 连接地址：ws://localhost:8080/ws/location/{droneId}
 * 
 * 消息格式：
 * - 客户端发送：{"type":"location", "longitude":108.9, "latitude":34.2, "address":"陕西省西安市"}
 * - 服务端响应：{"type":"locationAck", "message":"位置已接收并更新到无人机"}
 */
@Component
@ServerEndpoint("/ws/location/{droneId}")
public class LocationWebSocket {
    
    private static final Logger logger = LoggerFactory.getLogger(LocationWebSocket.class);
    
    // 存储所有在线的 WebSocket 会话（key 为 droneId）
    private static final Map<Integer, Session> SESSION_MAP = new ConcurrentHashMap<>();
    
    // 注入服务（通过静态变量）
    private static DroneOperationService droneOperationService;
    private static com.xync.mapper.DroneLocationTraceMapper traceMapper;
    
    @Autowired
    public void setDroneOperationService(DroneOperationService service) {
        LocationWebSocket.droneOperationService = service;
    }
    
    @Autowired
    public void setTraceMapper(com.xync.mapper.DroneLocationTraceMapper mapper) {
        LocationWebSocket.traceMapper = mapper;
    }
    
    /**
     * 连接建立成功调用
     */
    @OnOpen
    public void onOpen(Session session, @PathParam("droneId") Integer droneId) {
        SESSION_MAP.put(droneId, session);
        logger.info("无人机 {} WebSocket 已连接，当前在线数: {}", droneId, SESSION_MAP.size());
        
        try {
            JSONObject msg = new JSONObject();
            msg.put("type", "connected");
            msg.put("message", "位置服务已连接");
            session.getBasicRemote().sendText(msg.toJSONString());
        } catch (IOException e) {
            logger.error("发送欢迎消息失败", e);
        }
    }
    
    /**
     * 接收客户端消息
     */
    @OnMessage
    public void onMessage(String message, Session session, @PathParam("droneId") Integer droneId) {
        logger.info("收到无人机 {} 的消息: {}", droneId, message);
        
        try {
            JSONObject data = JSON.parseObject(message);
            String type = data.getString("type");
            
            if ("location".equals(type)) {
                Double longitude = data.getDouble("longitude");
                Double latitude = data.getDouble("latitude");
                String address = data.getString("address");
                
                logger.info("无人机 {} 位置更新 - 经度:{}, 纬度:{}, 地址:{}", 
                        droneId, longitude, latitude, address);
                
                // 更新指定无人机的位置
                updateDroneLocation(droneId, longitude, latitude, address);
                
                // 保存轨迹记录到数据库
                saveDroneTrace(droneId, longitude, latitude, address);
                
                JSONObject response = new JSONObject();
                response.put("type", "locationAck");
                response.put("message", "位置已接收并更新到无人机");
                session.getBasicRemote().sendText(response.toJSONString());
            }
        } catch (Exception e) {
            logger.error("处理消息失败", e);
        }
    }
    
    /**
     * 连接关闭调用
     */
    @OnClose
    public void onClose(Session session, @PathParam("droneId") Integer droneId) {
        SESSION_MAP.remove(droneId);
        logger.info("无人机 {} 断开连接，当前在线数: {}", droneId, SESSION_MAP.size());
    }
    
    /**
     * 发生错误时调用
     */
    @OnError
    public void onError(Session session, Throwable error, @PathParam("droneId") Integer droneId) {
        logger.error("无人机 {} WebSocket 错误", droneId, error);
    }
    
    /**
     * 更新无人机位置
     */
    private void updateDroneLocation(Integer droneId, Double longitude, Double latitude, String address) {
        try {
            if (droneOperationService != null) {
                // 根据 ID 查找无人机
                Drone drone = droneOperationService.getDroneById(droneId);
                
                if (drone != null) {
                    // 更新无人机位置
                    drone.setCurrentLongitude(longitude);
                    drone.setCurrentLatitude(latitude);
                    drone.setCurrentAddress(address != null ? address : "未知位置");
                    
                    // 保存到数据库
                    droneOperationService.updateDrone(drone);
                    
                    logger.info("✅ 无人机 {} ({}) 位置已更新 - 经度:{}, 纬度:{}, 地址:{}", 
                            droneId, drone.getDroneCode(), longitude, latitude, address);
                } else {
                    logger.warn("⚠️ 未找到 ID 为 {} 的无人机", droneId);
                }
            }
        } catch (Exception e) {
            logger.error("更新无人机位置失败", e);
        }
    }
    
    /**
     * 保存无人机轨迹记录
     */
    private void saveDroneTrace(Integer droneId, Double longitude, Double latitude, String address) {
        try {
            if (traceMapper != null) {
                DroneLocationTrace trace = new DroneLocationTrace();
                trace.setDroneId(droneId);
                trace.setLongitude(longitude);
                trace.setLatitude(latitude);
                trace.setAddress(address);
                trace.setStatus(1); // 正常飞行状态
                
                int result = traceMapper.insert(trace);
                if (result > 0) {
                    logger.debug("✅ 轨迹记录保存成功 - 无人机ID: {}, 记录ID: {}", droneId, trace.getId());
                }
            }
        } catch (Exception e) {
            logger.error("保存轨迹记录失败", e);
        }
    }
    
    /**
     * 向指定用户发送位置数据
     */
    public static void sendLocationToUser(Integer targetUserId, Double longitude, Double latitude, String address) {
        Session session = SESSION_MAP.get(targetUserId);
        if (session != null && session.isOpen()) {
            try {
                JSONObject msg = new JSONObject();
                msg.put("type", "realtimeLocation");
                msg.put("longitude", longitude);
                msg.put("latitude", latitude);
                msg.put("address", address);
                msg.put("timestamp", System.currentTimeMillis());
                
                session.getBasicRemote().sendText(msg.toJSONString());
                logger.info("已向用户 {} 推送位置", targetUserId);
            } catch (IOException e) {
                logger.error("推送位置失败", e);
            }
        } else {
            logger.warn("用户 {} 不在线或会话已关闭", targetUserId);
        }
    }
    
    /**
     * 广播位置给所有在线用户
     */
    public static void broadcastLocation(Double longitude, Double latitude, String address) {
        JSONObject msg = new JSONObject();
        msg.put("type", "broadcastLocation");
        msg.put("longitude", longitude);
        msg.put("latitude", latitude);
        msg.put("address", address);
        msg.put("timestamp", System.currentTimeMillis());
        
        String message = msg.toJSONString();
        
        for (Map.Entry<Integer, Session> entry : SESSION_MAP.entrySet()) {
            Session session = entry.getValue();
            if (session.isOpen()) {
                try {
                    session.getBasicRemote().sendText(message);
                } catch (IOException e) {
                    logger.error("广播位置给用户 {} 失败", entry.getKey(), e);
                }
            }
        }
    }
}
