package org.example.demo0.service;

import org.example.demo0.dao.OrderDao;
import org.example.demo0.entity.Order;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OrderService {

    @Autowired
    private OrderDao orderDao;

    public void createOrder(Order order) throws Exception {
        orderDao.createOrder(order);
    }

    public List<Order> getAllOrders() {
        return orderDao.findAll();
    }

    public void deleteOrder(String orderId) {
        orderDao.deleteOrder(orderId);
    }
}
