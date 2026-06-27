package com.xync.mapper;

import com.xync.pojo.Drone;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 无人机数据访问接口（Drone 表）
 * 
 * 提供无人机的增删改查、状态管理、位置更新、分配查询等功能
 */
@Mapper
public interface DroneMapper {
    
    /**
     * 查询所有无人机列表（含类型配置，按 ID 降序）
     * @return 无人机列表
     */
    @Select("SELECT * FROM drone ORDER BY id DESC")
    @Results(id = "droneMap", value = {
            @Result(property = "typeConfig", column = "type_config_id",
                    one = @One(select = "com.xync.mapper.DroneTypeConfigMapper.findById"))
    })
    List<Drone> findAllDrones();

    /**
     * 根据 ID 查询单架无人机详情（含类型配置）
     * @param id 无人机 ID
     * @return 无人机对象
     */
    @Select("SELECT * FROM drone WHERE id = #{id}")
    @ResultMap("droneMap")
    Drone findDroneById(@Param("id") Integer id);

    /**
     * 添加新无人机
     * @param drone 无人机对象
     * @return 影响的行数
     */
    @Insert("INSERT INTO drone(drone_code, status, update_time, remaining_power, " +
            "type_config_id) " +
            "VALUES(#{droneCode}, #{status}, #{updateTime}, #{remainingPower}, " +
            "#{typeConfigId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int addDrone(Drone drone);

    /**
     * 查询空闲且载重满足要求的无人机（电量最高优先）
     * @param weight 货物重量（kg）
     * @return 无人机对象（电量最高的空闲无人机）
     */
    @Select("<script>" +
            "SELECT d.* FROM drone d " +
            "INNER JOIN drone_type_config tc ON d.type_config_id = tc.id " +
            "WHERE d.status = 0 " +
            "AND tc.max_load >= #{weight} " +
            "ORDER BY d.remaining_power DESC LIMIT 1" +
            "</script>")
    Drone findIdleDroneByWeight(@Param("weight") Double weight);

    /**
     * 更新无人机状态（忙碌/空闲）
     * @param id 无人机 ID
     * @param status 新状态（0=空闲，1=忙碌）
     * @param updateTime 更新时间
     * @return 影响的行数
     */
    @Update("UPDATE drone SET status = #{status}, update_time = #{updateTime} WHERE id = #{id}")
    int updateDroneStatus(@Param("id") Integer id, @Param("status") Integer status,
                          @Param("updateTime") String updateTime);

    /**
     * 根据 ID 查询无人机（别名方法，含类型配置）
     * @param id 无人机 ID
     * @return 无人机对象
     */
    @Select("SELECT * FROM drone WHERE id = #{id}")
    @ResultMap("droneMap")
    Drone findById(@Param("id") Integer id);

    /**
     * 查询空闲且满足类型和载重要求的无人机（电量最高优先）
     * @param droneType 无人机类型名称（可选）
     * @param weight 货物重量（kg）
     * @return 无人机对象
     */
    @Select("<script>" +
            "SELECT d.* FROM drone d " +
            "INNER JOIN drone_type_config tc ON d.type_config_id = tc.id " +
            "WHERE d.status = 0 " +
            "AND tc.max_load >= #{weight} " +
            "<if test=\"droneType != null and droneType != ''\">" +
            "AND tc.type_name = #{droneType} " +
            "</if>" +
            "ORDER BY d.remaining_power DESC LIMIT 1" +
            "</script>")
    Drone findIdleDroneByTypeAndWeight(@Param("droneType") String droneType, @Param("weight") Double weight);

    /**
     * 查询空闲且满足载重要求的无人机（排除指定类型）
     * @param weight 货物重量（kg）
     * @param excludeType 要排除的无人机类型
     * @return 无人机对象
     */
    @Select("<script>" +
            "SELECT d.* FROM drone d " +
            "INNER JOIN drone_type_config tc ON d.type_config_id = tc.id " +
            "WHERE d.status = 0 " +
            "AND tc.max_load >= #{weight} " +
            "AND tc.type_name != #{excludeType} " +
            "ORDER BY d.remaining_power DESC LIMIT 1" +
            "</script>")
    Drone findIdleDroneByWeightExcludeType(@Param("weight") Double weight, @Param("excludeType") String excludeType);

    /**
     * 查询所有无人机类型名称（去重）
     * @return 类型名称列表
     */
    @Select("SELECT DISTINCT tc.type_name FROM drone d " +
            "INNER JOIN drone_type_config tc ON d.type_config_id = tc.id " +
            "WHERE d.type_config_id IS NOT NULL ORDER BY tc.type_name")
    List<String> findAllDroneTypes();

    /**
     * 根据类型名称查询无人机列表
     * @param droneType 无人机类型名称
     * @return 无人机列表
     */
    @Select("SELECT d.* FROM drone d " +
            "INNER JOIN drone_type_config tc ON d.type_config_id = tc.id " +
            "WHERE tc.type_name = #{droneType} ORDER BY d.id DESC")
    List<Drone> findDronesByType(@Param("droneType") String droneType);

    /**
     * 搜索无人机（支持编号、类型模糊搜索和状态筛选）
     * @param keyword 搜索关键词（无人机编号或类型名称）
     * @param status 状态筛选（可选）
     * @return 匹配的无人机列表
     */
    @Select("<script>" +
            "SELECT d.* FROM drone d " +
            "LEFT JOIN drone_type_config tc ON d.type_config_id = tc.id " +
            "WHERE 1=1" +
            "<if test=\"keyword != null and keyword != ''\">" +
            "AND (d.drone_code LIKE CONCAT('%', #{keyword}, '%') " +
            "OR tc.type_name LIKE CONCAT('%', #{keyword}, '%'))" +
            "</if>" +
            "<if test='status != null'>" +
            "AND d.status = #{status}" +
            "</if>" +
            "ORDER BY d.id DESC" +
            "</script>")
    @Results({
            @Result(property = "typeConfig", column = "type_config_id",
                    one = @One(select = "com.xync.mapper.DroneTypeConfigMapper.findById"))
    })
    List<Drone> searchDrones(@Param("keyword") String keyword, @Param("status") Integer status);

    /**
     * 删除无人机
     * @param id 无人机 ID
     * @return 影响的行数
     */
    @Delete("DELETE FROM drone WHERE id = #{id}")
    int deleteDrone(@Param("id") Integer id);

    /**
     * 更新无人机信息
     * @param drone 包含待更新字段的无人机对象
     * @return 影响的行数
     */
    @Update("UPDATE drone SET drone_code = #{droneCode}, status = #{status}, " +
            "remaining_power = #{remainingPower}, type_config_id = #{typeConfigId}, " +
            "update_time = #{updateTime} WHERE id = #{id}")
    int updateDrone(Drone drone);
    
    /**
     * 查询可用的无人机（状态为空闲）
     * @return 空闲无人机列表
     */
    @Select("SELECT * FROM drone WHERE status = 0 ORDER BY id")
    List<Drone> selectAvailableDrones();

    /**
     * 查询忙碌的无人机（状态为忙碌）
     * @return 忙碌无人机列表
     */
    @Select("SELECT * FROM drone WHERE status = 1 ORDER BY id")
    List<Drone> selectBusyDrones();

    /**
     * 查询分配给指定用户且状态为忙碌的无人机
     * @param userId 用户 ID
     * @return 该用户的忙碌无人机列表
     */
    @Select("SELECT d.* FROM drone d " +
            "INNER JOIN waybill w ON d.id = w.drone_id " +
            "WHERE d.status = 1 AND w.user_id = #{userId} " +
            "AND w.status = 1 " +
            "ORDER BY d.id")
    List<Drone> selectUserBusyDrones(@Param("userId") Integer userId);
    
    /**
     * 根据无人机编号查询
     * @param droneCode 无人机编号
     * @return 无人机对象
     */
    @Select("SELECT * FROM drone WHERE drone_code = #{droneCode}")
    @ResultMap("droneMap")
    Drone findByDroneCode(@Param("droneCode") String droneCode);
    
    /**
     * 更新无人机位置信息
     * @param drone 包含 id、经度、纬度、地址的无人机对象
     * @return 影响的行数
     */
    @Update("UPDATE drone SET current_longitude = #{currentLongitude}, " +
            "current_latitude = #{currentLatitude}, " +
            "current_address = #{currentAddress}, " +
            "update_time = NOW() " +
            "WHERE id = #{id}")
    int updateDroneLocation(Drone drone);

}
