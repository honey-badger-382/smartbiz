-- SmartBiz Phase 7 Migration: Add minimum stock threshold and adjustment log table
-- Compatible with MySQL 8.0 / 9.x (idempotent).

USE smartbiz_db;

SET @col_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'inventory'
    AND COLUMN_NAME = 'min_stock_quantity'
);

SET @alter_sql := IF(
  @col_exists = 0,
  'ALTER TABLE inventory ADD COLUMN min_stock_quantity INT NOT NULL DEFAULT 0 AFTER quantity',
  'SELECT ''min_stock_quantity already exists'' AS info'
);

PREPARE stmt FROM @alter_sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS inventory_adjustments (
  id BIGINT NOT NULL AUTO_INCREMENT,
  business_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  previous_quantity INT NOT NULL,
  adjustment_change INT NOT NULL,
  new_quantity INT NOT NULL,
  reason VARCHAR(255) NOT NULL,
  adjusted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_inv_adj_business_id (business_id),
  KEY idx_inv_adj_product_id (product_id),
  CONSTRAINT fk_inv_adj_business FOREIGN KEY (business_id) REFERENCES businesses (id) ON DELETE CASCADE,
  CONSTRAINT fk_inv_adj_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
