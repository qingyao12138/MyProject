package com.xync.mapper;

import com.xync.pojo.VoiceCommand;
import org.apache.ibatis.annotations.*;

import java.util.List;

public interface VoiceCommandMapper {

    @Insert("INSERT INTO voice_command (" +
            "user_id, command_text, original_audio_url, execute_status, execute_result, create_time, execute_time" +
            ") VALUES (" +
            "#{userId}, #{commandText}, #{originalAudioUrl}, #{executeStatus}, #{executeResult}, #{createTime}, #{executeTime}" +
            ")")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(VoiceCommand voiceCommand);

    @Update("<script>" +
            "UPDATE voice_command " +
            "<set>" +
            "<if test=\"commandText != null\">command_text = #{commandText},</if>" +
            "<if test=\"originalAudioUrl != null\">original_audio_url = #{originalAudioUrl},</if>" +
            "<if test=\"executeStatus != null\">execute_status = #{executeStatus},</if>" +
            "<if test=\"executeResult != null\">execute_result = #{executeResult},</if>" +
            "<if test=\"executeTime != null\">execute_time = #{executeTime},</if>" +
            "</set>" +
            "WHERE id = #{id}" +
            "</script>")
    int update(VoiceCommand voiceCommand);

    @Results(id = "voiceCommandResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "userId", column = "user_id"),
            @Result(property = "commandText", column = "command_text"),
            @Result(property = "originalAudioUrl", column = "original_audio_url"),
            @Result(property = "executeStatus", column = "execute_status"),
            @Result(property = "executeResult", column = "execute_result"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "executeTime", column = "execute_time")
    })
    @Select("SELECT * FROM voice_command WHERE id = #{id}")
    VoiceCommand selectById(@Param("id") Integer id);

    @ResultMap("voiceCommandResult")
    @Select("SELECT * FROM voice_command WHERE user_id = #{userId} ORDER BY create_time DESC")
    List<VoiceCommand> selectByUserId(@Param("userId") Integer userId);

    @Delete("DELETE FROM voice_command WHERE id = #{id}")
    int deleteById(@Param("id") Integer id);
}
