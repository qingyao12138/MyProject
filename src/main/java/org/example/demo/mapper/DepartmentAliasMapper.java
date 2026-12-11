package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.DepartmentAlias;

import java.util.List;

@Mapper
public interface DepartmentAliasMapper extends BaseMapper<DepartmentAlias> {

    /** 图谱里「未挂接到正式部门」的部门节点：导航用了某个叫法，但部门表里对不上 */
    @Select("""
            SELECT name FROM graph_entity
            WHERE type = 'DEPARTMENT' AND props LIKE '%"canonical":false%'
            ORDER BY name
            """)
    List<String> unmatchedGraphDepartments();
}
