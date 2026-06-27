package com.xync.mapper;

import com.xync.pojo.WaybillComment;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface WaybillCommentMapper {

    // 插入评价
    @Insert("INSERT INTO waybill_comment (waybill_id, user_id, username, rating, content, create_time) " +
            "VALUES (#{waybillId}, #{userId}, #{username}, #{rating}, #{content}, NOW())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(WaybillComment comment);

    // 根据运单 ID 查询评价
    @Select("SELECT * FROM waybill_comment WHERE waybill_id = #{waybillId} ORDER BY create_time DESC")
    @Results(id = "WaybillCommentResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "waybillId", column = "waybill_id"),
            @Result(property = "userId", column = "user_id"),
            @Result(property = "username", column = "username"),
            @Result(property = "rating", column = "rating"),
            @Result(property = "content", column = "content"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "replyContent", column = "reply_content"),
            @Result(property = "replyUserId", column = "reply_user_id"),
            @Result(property = "replyUsername", column = "reply_username"),
            @Result(property = "replyTime", column = "reply_time")
    })
    List<WaybillComment> selectByWaybillId(@Param("waybillId") Integer waybillId);

    // 根据用户 ID 和运单 ID 查询是否已评价
    @Select("SELECT * FROM waybill_comment WHERE user_id = #{userId} AND waybill_id = #{waybillId}")
    @ResultMap("WaybillCommentResult")
    WaybillComment selectByUserIdAndWaybillId(@Param("userId") Integer userId, @Param("waybillId") Integer waybillId);

    // 查询所有评价（带筛选）
    @Select("<script>" +
            "SELECT * FROM waybill_comment " +
            "<where>" +
            "  <if test='rating != null'>" +
            "    AND rating = #{rating}" +
            "  </if>" +
            "</where>" +
            " ORDER BY create_time DESC" +
            "</script>")
    @ResultMap("WaybillCommentResult")
    List<WaybillComment> selectAll(@Param("rating") Integer rating);

    // 查询所有评价（带筛选）- 别名方法
    default List<WaybillComment> getAllComments(Integer rating) {
        return selectAll(rating);
    }


    // 回复评价
    @Update("UPDATE waybill_comment " +
            "SET reply_content = #{replyContent}, " +
            "    reply_user_id = #{replyUserId}, " +
            "    reply_username = #{replyUsername}, " +
            "    reply_time = NOW() " +
            "WHERE id = #{commentId}")
    int reply(@Param("commentId") Integer commentId,
              @Param("replyContent") String replyContent,
              @Param("replyUserId") Integer replyUserId,
              @Param("replyUsername") String replyUsername);

    // 根据 ID 查询评价
    @Select("SELECT * FROM waybill_comment WHERE id = #{id}")
    @ResultMap("WaybillCommentResult")
    WaybillComment selectById(Integer id);
}