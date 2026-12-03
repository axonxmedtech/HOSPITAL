-- Unit prices as exact money (audit 2.2, owner-approved 2026-12-03). They were DOUBLE, which
-- cannot hold most rupee-and-paise amounts exactly and drifts in totals. DECIMAL(12,2) keeps
-- every existing value rounded to the paisa.
--
-- flyway:safety-ack: MODIFY only changes unit_price from DOUBLE to DECIMAL(12,2) (nullable, as before); every existing value is kept, rounded to the paisa. No column or row is dropped, and each ALTER runs only while the column is still DOUBLE/FLOAT.
-- Each step runs only when the table exists and the column is still DOUBLE: hospital_inventory and
-- hospital_inventory_purchase are created by Hibernate (after Flyway) on a fresh database, where the
-- entity already declares DECIMAL(12,2). Idempotent: DatabaseMigrationRunner does the same on
-- non-Flyway profiles.

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'medicines' AND COLUMN_NAME = 'unit_price' AND DATA_TYPE IN ('double', 'float')) > 0,
  'ALTER TABLE medicines MODIFY COLUMN unit_price DECIMAL(12,2) NULL', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'medicine_stock_batches' AND COLUMN_NAME = 'unit_price' AND DATA_TYPE IN ('double', 'float')) > 0,
  'ALTER TABLE medicine_stock_batches MODIFY COLUMN unit_price DECIMAL(12,2) NULL', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'medicine_purchase' AND COLUMN_NAME = 'unit_price' AND DATA_TYPE IN ('double', 'float')) > 0,
  'ALTER TABLE medicine_purchase MODIFY COLUMN unit_price DECIMAL(12,2) NULL', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'hospital_inventory' AND COLUMN_NAME = 'unit_price' AND DATA_TYPE IN ('double', 'float')) > 0,
  'ALTER TABLE hospital_inventory MODIFY COLUMN unit_price DECIMAL(12,2) NULL', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'hospital_inventory_purchase' AND COLUMN_NAME = 'unit_price' AND DATA_TYPE IN ('double', 'float')) > 0,
  'ALTER TABLE hospital_inventory_purchase MODIFY COLUMN unit_price DECIMAL(12,2) NULL', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
