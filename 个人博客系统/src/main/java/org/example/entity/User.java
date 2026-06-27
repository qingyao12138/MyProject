/**\n * 用户实体类\n * 用于表示系统中的用户对象，包含用户的基本信息和权限判断\n * 使用Lombok的@Data注解自动生成getter、setter、toString、equals、hashCode等方法\n */
package org.example.entity;

import lombok.Data;

import java.util.Date;

@Data
public class User {
    /**\n     * 用户的唯一标识ID\n     */
    private Long id;
    
    /**\n     * 用户名\n     */
    private String username;
    
    /**\n     * 用户密码\n     */
    private String password;
    
    /**\n     * 用户邮箱\n     */
    private String email;
    
    /**\n     * 用户头像路径\n     */
    private String avatar;
    
    /**\n     * 用户创建时间\n     */
    private Date createTime;

    // 通过用户名判断是否为管理员
    /**\n     * 判断当前用户是否为管理员\n     * 通过用户名是否为"admin"来判断\n     * \n     * @return 如果是管理员返回true，否则返回false\n     */
    public boolean isAdmin() {
        return "admin".equals(this.username);
    }
    
    @Override
    /**\n     * 重写toString方法，返回用户信息的字符串表示\n     * \n     * @return 包含用户ID、用户名、邮箱和创建时间的字符串\n     */
    public String toString() {
        return "User{" +
                "id=" + id +
                ", username='" + username + '\'' +
                ", email='" + email + '\'' +
                ", createTime=" + createTime +
                '}';
    }
}