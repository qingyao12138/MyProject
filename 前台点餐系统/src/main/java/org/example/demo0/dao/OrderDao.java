package org.example.demo0.dao;

import com.fasterxml.jackson.core.type.TypeReference;
import org.example.demo0.entity.Order;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;

@Repository
public class OrderDao {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ObjectMapper objectMapper;

    public void createOrder(Order order) throws Exception {
        String sql = "INSERT INTO orders (id, ordered_food, total_price) VALUES (?, ?, ?)";
        String orderedFoodJson = objectMapper.writeValueAsString(order.getOrderedFood());
        jdbcTemplate.update(sql, order.getId(), orderedFoodJson, order.getTotalPrice());
    }

    public List<Order> findAll() {
        String sql = "SELECT * FROM orders";
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            Order order = new Order();
            order.setId(rs.getString("id"));
            order.setOrderNumber(rs.getInt("order_number"));
            order.setTotalPrice(rs.getDouble("total_price"));
            java.sql.Timestamp createTime = rs.getTimestamp("create_time");
            order.setCreateTime(createTime != null ? createTime.toString() : "");
            try {
                String orderedFoodJson = rs.getString("ordered_food");
                if (orderedFoodJson != null) {
                    order.setOrderedFood(objectMapper.readValue(
                            orderedFoodJson,
                            new TypeReference<List<Order.OrderItem>>() {}
                    ));
                } else {
                    order.setOrderedFood(new ArrayList<>());
                }
            } catch (Exception e) {
                order.setOrderedFood(new ArrayList<>());
            }
            return order;
        });
    }

    public void deleteOrder(String orderId) {
        jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
    }
}
