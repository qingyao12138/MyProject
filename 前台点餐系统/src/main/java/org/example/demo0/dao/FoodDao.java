package org.example.demo0.dao;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import org.example.demo0.entity.Food;

@Repository
public class FoodDao {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public List<Food> findAll() {
        return jdbcTemplate.query(
                "SELECT id, category, name, price FROM food",
                new BeanPropertyRowMapper<>(Food.class)
        );
    }

    public List<Food> findByCategory(String category) {
        return jdbcTemplate.query(
                "SELECT id, category, name, price FROM food WHERE category = ?",
                new BeanPropertyRowMapper<>(Food.class),
                category
        );
    }

    public int addFood(Food food) {
        String sql = "INSERT INTO food (category, name, price) VALUES (?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, food.getCategory());
            ps.setString(2, food.getName());
            ps.setDouble(3, food.getPrice());
            return ps;
        }, keyHolder);

        return keyHolder.getKey().intValue();
    }

    public void updateFood(Food food) {
        jdbcTemplate.update(
                "UPDATE food SET category = ?, name = ?, price = ? WHERE id = ?",
                food.getCategory(), food.getName(), food.getPrice(), food.getId()
        );
    }

    public void deleteFood(Integer id) {
        jdbcTemplate.update(
                "DELETE FROM food WHERE id = ?",
                id
        );
    }
}
