-- OT charges reach the IPD bill (audit 1.6). A theatre may carry an hourly rate; a surgery may
-- carry the surgeon's and the anaesthetist's fee. On completion the IPD bill gets one line for
-- each that is set, tagged with the surgery number so it is never added twice.
--
-- Additive only. Idempotent: DatabaseMigrationRunner adds the same columns on non-Flyway profiles.

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'ot_rooms' AND COLUMN_NAME = 'charge_per_hour') > 0,
  'SELECT 1', 'ALTER TABLE ot_rooms ADD COLUMN charge_per_hour DECIMAL(10,2) NULL'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'surgeries' AND COLUMN_NAME = 'surgeon_fee') > 0,
  'SELECT 1', 'ALTER TABLE surgeries ADD COLUMN surgeon_fee DECIMAL(10,2) NULL'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'surgeries' AND COLUMN_NAME = 'anaesthetist_fee') > 0,
  'SELECT 1', 'ALTER TABLE surgeries ADD COLUMN anaesthetist_fee DECIMAL(10,2) NULL'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
