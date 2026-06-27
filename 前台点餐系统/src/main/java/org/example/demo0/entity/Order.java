package org.example.demo0.entity;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class Order {
    private String id;                      //订单id
    private int orderNumber;                //订单编号
    private List<OrderItem> orderedFood;    //菜品列表
    private double totalPrice;              //总价格
    private String createTime;              //创建时间

    public Order() {
        this.orderedFood = new ArrayList<>();
    }

    @Data
    public static class OrderItem {
        private String name;            //菜品名称
        private int quantity;           //数量
        private double price;           //单价
    }
}
