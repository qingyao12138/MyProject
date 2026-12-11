package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.example.demo.entity.UserMemory;

import java.util.List;

@Mapper
public interface UserMemoryMapper extends BaseMapper<UserMemory> {

    /**
     * 批量累加命中次数，命中次数决定注入时的优先级
     */
    @Update("<script>UPDATE user_memory SET hit_count = hit_count + 1 WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    int increaseHit(@Param("ids") List<Long> ids);
}
