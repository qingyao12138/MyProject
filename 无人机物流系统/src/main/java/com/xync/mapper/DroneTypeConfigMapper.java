package com.xync.mapper;

import com.xync.pojo.DroneTypeConfig;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface DroneTypeConfigMapper {
    // 查询所有无人机类型配置
    @Select("SELECT * FROM drone_type_config ORDER BY id")
    List<DroneTypeConfig> findAllConfigs();

    // 根据类型名称查询配置
    @Select("SELECT * FROM drone_type_config WHERE type_name = #{typeName}")
    DroneTypeConfig findByTypeName(@Param("typeName") String typeName);

    // 根据 ID 查询配置
    @Select("SELECT * FROM drone_type_config WHERE id = #{id}")
    DroneTypeConfig findById(@Param("id") Integer id);

    // 添加类型配置
    @Insert("INSERT INTO drone_type_config(type_name, min_load, max_load, max_distance, " +
            "min_duration, max_duration, min_speed, max_speed, obstacle_level, description, icon) " +
            "VALUES(#{typeName}, #{minLoad}, #{maxLoad}, #{maxDistance}, " +
            "#{minDuration}, #{maxDuration}, #{minSpeed}, #{maxSpeed}, " +
            "#{obstacleLevel}, #{description}, #{icon})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int addConfig(DroneTypeConfig config);

    // 更新类型配置
    @Update("UPDATE drone_type_config SET " +
            "type_name = #{typeName}, min_load = #{minLoad}, max_load = #{maxLoad}, " +
            "max_distance = #{maxDistance}, min_duration = #{minDuration}, " +
            "max_duration = #{maxDuration}, min_speed = #{minSpeed}, " +
            "max_speed = #{maxSpeed}, obstacle_level = #{obstacleLevel}, " +
            "description = #{description}, icon = #{icon} " +
            "WHERE id = #{id}")
    int updateConfig(DroneTypeConfig config);
}
