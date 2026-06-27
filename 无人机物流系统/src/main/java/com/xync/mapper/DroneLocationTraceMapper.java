package com.xync.mapper;

import com.xync.pojo.DroneLocationTrace;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 无人机轨迹 Mapper
 */
public interface DroneLocationTraceMapper {

    /**
     * 插入轨迹记录
     */
    @Insert("INSERT INTO drone_location_trace (" +
            "drone_id, longitude, latitude, address, altitude, speed, battery_level, status" +
            ") VALUES (" +
            "#{droneId}, #{longitude}, #{latitude}, #{address}, #{altitude}, #{speed}, #{batteryLevel}, #{status}" +
            ")")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(DroneLocationTrace trace);

    /**
     * 根据无人机ID查询历史轨迹(按时间倒序)
     */
    @Results(id = "traceResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "droneId", column = "drone_id"),
            @Result(property = "longitude", column = "longitude"),
            @Result(property = "latitude", column = "latitude"),
            @Result(property = "address", column = "address"),
            @Result(property = "altitude", column = "altitude"),
            @Result(property = "speed", column = "speed"),
            @Result(property = "batteryLevel", column = "battery_level"),
            @Result(property = "status", column = "status"),
            @Result(property = "createTime", column = "create_time")
    })
    @Select("SELECT * FROM drone_location_trace WHERE drone_id = #{droneId} ORDER BY create_time DESC LIMIT #{limit}")
    List<DroneLocationTrace> selectByDroneId(@Param("droneId") Integer droneId, @Param("limit") Integer limit);

    /**
     * 查询所有无人机的最新位置
     */
    @ResultMap("traceResult")
    @Select("SELECT t1.* FROM drone_location_trace t1 " +
            "INNER JOIN (" +
            "  SELECT drone_id, MAX(create_time) as max_time " +
            "  FROM drone_location_trace " +
            "  GROUP BY drone_id" +
            ") t2 ON t1.drone_id = t2.drone_id AND t1.create_time = t2.max_time")
    List<DroneLocationTrace> selectLatestPositions();

    /**
     * 删除指定无人机超过N天的轨迹记录
     */
    @Delete("DELETE FROM drone_location_trace WHERE drone_id = #{droneId} AND create_time < DATE_SUB(NOW(), INTERVAL #{days} DAY)")
    int deleteOldTraces(@Param("droneId") Integer droneId, @Param("days") Integer days);
}
