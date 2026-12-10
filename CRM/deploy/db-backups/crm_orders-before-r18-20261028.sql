-- MySQL dump 10.13  Distrib 8.0.46, for Linux (x86_64)
--
-- Host: localhost    Database: crm_geo
-- ------------------------------------------------------
-- Server version	8.0.46

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `crm_orders`
--

DROP TABLE IF EXISTS `crm_orders`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `crm_orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_no` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `opportunity_id` bigint DEFAULT NULL,
  `customer_id` bigint NOT NULL,
  `contact_id` bigint DEFAULT NULL,
  `product_id` bigint NOT NULL,
  `quantity` int NOT NULL,
  `amount_before` decimal(14,2) NOT NULL,
  `amount_after` decimal(14,2) NOT NULL,
  `order_date` date NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `pay_method` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `pay_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `paid_at` datetime DEFAULT NULL,
  `sender_info` varchar(300) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `receiver_info` varchar(300) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `alt_address` varchar(300) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `tracking_no` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `owner_id` bigint NOT NULL,
  `collaborators` json DEFAULT NULL,
  `remark` text COLLATE utf8mb4_unicode_ci,
  `created_by` bigint NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `contract_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `received_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `contract_file` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `won_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `order_no` (`order_no`),
  KEY `ix_crm_orders_customer_id` (`customer_id`),
  KEY `ix_crm_orders_owner_id` (`owner_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `crm_orders`
--

LOCK TABLES `crm_orders` WRITE;
/*!40000 ALTER TABLE `crm_orders` DISABLE KEYS */;
INSERT INTO `crm_orders` VALUES (1,'HTBZ20261027-046',1,1,NULL,1,1,16000.00,16000.00,'2026-10-27','draft',NULL,'unpaid',NULL,NULL,NULL,NULL,NULL,25,NULL,'由机会「咸阳师范学院·1027」转出',25,'2026-10-27 18:13:04','2026-10-27 18:13:04',16000.00,10000.00,NULL,'2026-10-27 00:00:00'),(2,'HTBZ20261027-047',2,1,NULL,1,1,12000.00,12000.00,'2026-10-27','draft',NULL,'unpaid',NULL,NULL,NULL,NULL,NULL,25,NULL,'由机会「咸阳师范学院·1027(2)」转出',25,'2026-10-27 18:20:46','2026-10-27 18:20:46',12000.00,0.00,NULL,'2026-10-27 00:00:00');
/*!40000 ALTER TABLE `crm_orders` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-10-28  9:04:38
