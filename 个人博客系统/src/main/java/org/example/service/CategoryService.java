/**\n * 分类服务接口\n * 定义了文章分类相关的业务操作方法，包括分类的增删改查等功能\n */
package org.example.service;

import org.example.entity.Category;

import java.util.List;

public interface CategoryService {

    /**\n     * 获取所有分类信息\n     * \n     * @return 所有分类的列表\n     */
    List<Category> listAll();

    /**\n     * 根据ID获取分类信息\n     * \n     * @param id 分类的唯一标识ID\n     * @return 对应ID的分类对象，如果不存在则返回null\n     */
    Category getById(Long id);

    /**\n     * 保存或更新分类信息\n     * \n     * @param category 要保存或更新的分类对象\n     */
    void saveOrUpdate(Category category);

    /**\n     * 根据ID删除分类\n     * \n     * @param id 要删除的分类ID\n     */
    void deleteById(Long id);
}