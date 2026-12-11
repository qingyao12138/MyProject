package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.Permission;

import java.util.List;

@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {

    /** 全量权限点，按模块与展示顺序排列 */
    @Select("SELECT * FROM permissions ORDER BY sort, id")
    List<Permission> selectAllOrdered();

    /**
     * 有效权限（鉴权链每次请求调用）：
     *（角色继承 ∪ 账号授予）− 账号收回。
     * <p>
     * 用一条 SQL 算完而不是三次查询再在内存里做集合运算——这三步的中间结果
     * 不应离开数据库，也避免并发修改权限时读到「半新半旧」的组合。
     */
    @Select("""
            SELECT p.code FROM permissions p
            INNER JOIN role_permissions rp ON rp.permission_id = p.id
            INNER JOIN user_roles ur ON ur.role_id = rp.role_id
            WHERE ur.user_id = #{userId}
            UNION
            SELECT p.code FROM permissions p
            INNER JOIN user_permissions up ON up.permission_id = p.id
            WHERE up.user_id = #{userId} AND up.granted = 1
            EXCEPT
            SELECT p.code FROM permissions p
            INNER JOIN user_permissions up ON up.permission_id = p.id
            WHERE up.user_id = #{userId} AND up.granted = 0
            """)
    List<String> selectEffectiveCodes(@Param("userId") Long userId);

    /** 账号额外授予的权限码 */
    @Select("""
            SELECT p.code FROM permissions p
            INNER JOIN user_permissions up ON up.permission_id = p.id
            WHERE up.user_id = #{userId} AND up.granted = 1
            ORDER BY p.sort
            """)
    List<String> selectGrantedCodes(@Param("userId") Long userId);

    /** 账号从角色继承中收回的权限码 */
    @Select("""
            SELECT p.code FROM permissions p
            INNER JOIN user_permissions up ON up.permission_id = p.id
            WHERE up.user_id = #{userId} AND up.granted = 0
            ORDER BY p.sort
            """)
    List<String> selectRevokedCodes(@Param("userId") Long userId);
}
