package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.DocumentChunk;

import java.util.List;

@Mapper
public interface DocumentChunkMapper extends BaseMapper<DocumentChunk> {

    @Select("SELECT dc.id, dc.document_id, dc.content, dc.page_num, " +
            "1 - (dc.embedding <=> #{queryVector}::vector) AS similarity " +
            "FROM document_chunks dc " +
            "ORDER BY dc.embedding <=> #{queryVector}::vector " +
            "LIMIT #{topK}")
    List<DocumentChunk> searchBySimilarity(@Param("queryVector") String queryVector, @Param("topK") int topK);
}
