/**\n * 分类数据访问接口\n * 定义了与分类表相关的数据库操作方法，包括分类的增删改查等功能\n * 使用MyBatis注解方式实现SQL映射\n */
package org.example.mapper;

import org.example.entity.Category;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface CategoryMapper {

    /**\n     * 查询所有分类\n     * 按ID倒序排列\n     * \n     * @return 所有分类的列表\n     */
    @Select("SELECT id, name, description, create_time FROM category ORDER BY id DESC")
    List<Category> findAll();

    /**\n     * 根据ID查询分类\n     * \n     * @param id 分类的唯一标识ID\n     * @return 对应ID的分类对象，如果不存在则返回null\n     */
    @Select("SELECT id, name, description, create_time FROM category WHERE id = #{id}")
    Category findById(@Param("id") Long id);

    /**\n     * 插入新分类\n     * 将分类对象插入到分类表中，并自动生成主键ID\n     * \n     * @param category 要插入的分类对象\n     */
    @Insert("INSERT INTO category(name, description, create_time) VALUES(#{name}, #{description}, now())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Category category);

    /**\n     * 更新分类信息\n     * 根据分类ID更新分类的名称和描述\n     * \n     * @param category 要更新的分类对象\n     */
    @Update("UPDATE category SET name = #{name}, description = #{description} WHERE id = #{id}")
    void update(Category category);

    /**\n     * 根据ID删除分类\n     * \n     * @param id 要删除的分类ID\n     */
    @Delete("DELETE FROM category WHERE id = #{id}")
    void deleteById(@Param("id") Long id);
}