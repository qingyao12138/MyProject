package com.xync.mapper;

import com.xync.pojo.DroneOperation;
import org.apache.ibatis.annotations.*;

import java.util.List;

public interface DroneOperationMapper {

    @Insert("INSERT INTO drone_operation (" +
            "drone_id, user_id, operation_type, operation_name, operation_result, " +
            "operation_status, voice_command, ai_response, create_time, execute_time" +
            ") VALUES (" +
            "#{droneId}, #{userId}, #{operationType}, #{operationName}, #{operationResult}, " +
            "#{operationStatus}, #{voiceCommand}, #{aiResponse}, #{createTime}, #{executeTime}" +
            ")")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(DroneOperation operation);

    @Update("<script>" +
            "UPDATE drone_operation " +
            "<set>" +
            "<if test=\"droneId != null\">drone_id = #{droneId},</if>" +
            "<if test=\"userId != null\">user_id = #{userId},</if>" +
            "<if test=\"operationType != null\">operation_type = #{operationType},</if>" +
            "<if test=\"operationName != null\">operation_name = #{operationName},</if>" +
            "<if test=\"operationResult != null\">operation_result = #{operationResult},</if>" +
            "<if test=\"operationStatus != null\">operation_status = #{operationStatus},</if>" +
            "<if test=\"voiceCommand != null\">voice_command = #{voiceCommand},</if>" +
            "<if test=\"aiResponse != null\">ai_response = #{aiResponse},</if>" +
            "<if test=\"executeTime != null\">execute_time = #{executeTime},</if>" +
            "</set>" +
            "WHERE id = #{id}" +
            "</script>")
    int update(DroneOperation operation);

    @Results(id = "droneOperationResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "droneId", column = "drone_id"),
            @Result(property = "userId", column = "user_id"),
            @Result(property = "operationType", column = "operation_type"),
            @Result(property = "operationName", column = "operation_name"),
            @Result(property = "operationResult", column = "operation_result"),
            @Result(property = "operationStatus", column = "operation_status"),
            @Result(property = "voiceCommand", column = "voice_command"),
            @Result(property = "aiResponse", column = "ai_response"),
            @Result(property = "imageUrl", column = "image_url"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "executeTime", column = "execute_time")
    })
    @Select("SELECT * FROM drone_operation WHERE id = #{id}")
    DroneOperation selectById(@Param("id") Integer id);

    @ResultMap("droneOperationResult")
    @Select("SELECT * FROM drone_operation WHERE user_id = #{userId} ORDER BY create_time DESC")
    List<DroneOperation> selectByUserId(@Param("userId") Integer userId);

    @ResultMap("droneOperationResult")
    @Select("SELECT * FROM drone_operation WHERE drone_id = #{droneId} ORDER BY create_time DESC")
    List<DroneOperation> selectByDroneId(@Param("droneId") Integer droneId);

    @Delete("DELETE FROM drone_operation WHERE id = #{id}")
    int deleteById(@Param("id") Integer id);
    
    /**
     * 更新图片 URL
     */
    @Update("UPDATE drone_operation SET image_url = #{imageUrl} WHERE id = #{id}")
    void updateImageUrl(@Param("id") Integer id, @Param("imageUrl") String imageUrl);

}
