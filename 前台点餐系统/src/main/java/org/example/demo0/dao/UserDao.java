package org.example.demo0.dao;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import org.example.demo0.entity.User;

@Repository
public class UserDao {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public List<User> findAll() {
        return jdbcTemplate.query(
                "SELECT id, password FROM user",
                new BeanPropertyRowMapper<>(User.class)
        );
    }

    public User findById(String id) {
        List<User> users = jdbcTemplate.query(
                "SELECT id, password FROM user WHERE id = ?",
                new BeanPropertyRowMapper<>(User.class),
                id
        );
        return users.isEmpty() ? null : users.get(0);
    }
}
