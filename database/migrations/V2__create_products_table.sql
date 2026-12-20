-- SmartBiz Phase 5 Migration: Create products table
-- Run against smartbiz_db after Phase 1-3 tables (users, businesses) exist.

USE smartbiz_db;

CREATE TABLE IF NOT EXISTS products (
  id BIGINT NOT NULL AUTO_INCREMENT,
  business_id BIGINT NOT NULL,
  name VARCHAR(150) NOT NULL,
  category VARCHAR(80) NOT NULL,
  selling_price DECIMAL(10, 2) NOT NULL,
  cost_price DECIMAL(10, 2) NOT NULL,
  unit VARCHAR(30) NOT NULL,
  description VARCHAR(500) NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  -- Bakery-specific fields
  shelf_life_days INT NULL,
  perishable BOOLEAN NULL,
  allergens VARCHAR(255) NULL,
  batch_size INT NULL,
  -- Stationery-specific fields
  sku VARCHAR(60) NULL,
  brand VARCHAR(100) NULL,
  pack_size INT NULL,
  variant VARCHAR(100) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_products_business_id (business_id),
  KEY idx_products_business_active (business_id, active),
  KEY idx_products_business_category (business_id, category),
  CONSTRAINT fk_products_business FOREIGN KEY (business_id) REFERENCES businesses (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
