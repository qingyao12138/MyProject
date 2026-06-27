package org.example.demo0.controller;

import org.example.demo0.entity.Order;
import org.example.demo0.service.OrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class OrderController {

    @Autowired
    private OrderService orderService;

    @PostMapping("/submitOrder")
    public ResponseEntity<?> submitOrder(@RequestBody Order order) {
        try {
            orderService.createOrder(order);
            return ResponseEntity.ok().body(Map.of("success", true, "message", "订单提交成功"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("success", false, "message", "订单提交失败: " + e.getMessage()));
        }
    }

    @PostMapping("/deleteOrder")
    public ResponseEntity<?> deleteOrder(@RequestParam String orderId) {
        try {
            orderService.deleteOrder(orderId);
            return ResponseEntity.ok().body(Map.of("success", true, "message", "订单删除成功"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("success", false, "message", "订单删除失败: " + e.getMessage()));
        }
    }
}
