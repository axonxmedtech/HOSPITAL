-- Add optional 12-digit Aadhar number to patients.
-- Idempotent so both Flyway-managed and Hibernate-ddl-auto databases stay aligned.

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'patients' AND COLUMN_NAME = 'aadhar_number') = 0,
  'ALTER TABLE patients ADD COLUMN aadhar_number VARCHAR(12) NULL', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
