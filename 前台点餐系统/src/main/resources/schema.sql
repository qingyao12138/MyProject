-- 创建数据库
CREATE DATABASE IF NOT EXISTS order_system CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE order_system;

-- 用户表
CREATE TABLE IF NOT EXISTS `user` (
    `id` VARCHAR(50) PRIMARY KEY COMMENT '用户账号',
    `password` VARCHAR(100) NOT NULL COMMENT '密码'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 菜品表
CREATE TABLE IF NOT EXISTS `food` (
    `id` INT PRIMARY KEY AUTO_INCREMENT COMMENT '菜品ID',
    `category` VARCHAR(50) NOT NULL COMMENT '菜品分类',
    `name` VARCHAR(100) NOT NULL COMMENT '菜品名称',
    `price` DOUBLE NOT NULL COMMENT '价格'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜品表';

-- 订单表
CREATE TABLE IF NOT EXISTS `orders` (
    `id` VARCHAR(50) PRIMARY KEY COMMENT '订单ID',
    `order_number` INT NOT NULL AUTO_INCREMENT COMMENT '订单编号',
    `ordered_food` JSON COMMENT '菜品列表(JSON)',
    `total_price` DOUBLE NOT NULL COMMENT '总价',
    `create_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY `uk_order_number` (`order_number`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单表';

-- 插入测试数据
INSERT INTO `user` (`id`, `password`) VALUES ('admin', '123456');
