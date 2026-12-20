-- SmartBiz Phase 8 Migration: Create predictions table for Bakery ML demand forecasts
-- Run against smartbiz_db after Phase 5-7 tables exist.

USE smartbiz_db;

CREATE TABLE IF NOT EXISTS predictions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  business_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  target_date DATE NOT NULL,
  current_stock INT NOT NULL,
  predicted_demand INT NOT NULL,
  recommended_additional_units INT NOT NULL,
  recommendation_message VARCHAR(500) NOT NULL,
  model_name VARCHAR(80) NOT NULL,
  data_source VARCHAR(30) NOT NULL,
  mae DECIMAL(10, 4) NULL,
  rmse DECIMAL(10, 4) NULL,
  baseline_mae DECIMAL(10, 4) NULL,
  history_days_used INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_predictions_business_id (business_id),
  KEY idx_predictions_product_date (product_id, target_date),
  CONSTRAINT fk_predictions_business FOREIGN KEY (business_id) REFERENCES businesses (id) ON DELETE CASCADE,
  CONSTRAINT fk_predictions_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
