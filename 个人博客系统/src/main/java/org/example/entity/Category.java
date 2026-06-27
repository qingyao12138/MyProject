/**\n * 分类实体类\n * 用于表示系统中的文章分类对象，包含分类的基本信息\n * 使用Lombok的@Data注解自动生成getter、setter、toString、equals、hashCode等方法\n */
package org.example.entity;

import lombok.Data;

import java.util.Date;

@Data
public class Category {
    /**\n     * 分类的唯一标识ID\n     */
    private Long id;
    
    /**\n     * 分类名称\n     */
    private String name;
    
    /**\n     * 分类描述\n     */
    private String description;
    
    /**\n     * 分类创建时间\n     */
    private Date createTime;
}