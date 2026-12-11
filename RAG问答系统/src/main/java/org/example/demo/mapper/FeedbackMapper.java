package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.demo.entity.Feedback;

@Mapper
public interface FeedbackMapper extends BaseMapper<Feedback> {
}
