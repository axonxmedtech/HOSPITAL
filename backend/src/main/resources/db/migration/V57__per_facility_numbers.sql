-- Per-facility record numbers (audit 1.8/1.9). A new facility's first patient is PAT1 and its
-- first visit OPD-1, instead of a number taken from the platform-wide row id.
--
-- 1. tenant_counters: the next number per facility and kind (seeded by the application from the
--    facility's highest existing number, so nothing is reissued and existing numbers stay).
-- 2. opd.hospital_id: the visit's facility (the patient's), backfilled.
-- 3. opd.case_id becomes unique per facility instead of across the platform.
--
-- Additive except for replacing the global unique index on opd.case_id. Idempotent:
-- DatabaseMigrationRunner.ensurePerFacilityNumbers does the same on non-Flyway profiles.

CREATE TABLE IF NOT EXISTS tenant_counters (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  counter_name VARCHAR(20) NOT NULL,
  next_value BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_counter (hospital_id, counter_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'opd' AND COLUMN_NAME = 'hospital_id') > 0,
  'SELECT 1', 'ALTER TABLE opd ADD COLUMN hospital_id BIGINT NULL'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE opd o JOIN patients p ON p.id = o.patient_id SET o.hospital_id = p.hospital_id WHERE o.hospital_id IS NULL;

-- Drop the platform-wide unique index on case_id, whatever Hibernate named it.
SET @idx := (SELECT s.INDEX_NAME FROM information_schema.STATISTICS s
  WHERE s.TABLE_SCHEMA = DATABASE() AND s.TABLE_NAME = 'opd' AND s.COLUMN_NAME = 'case_id'
    AND s.NON_UNIQUE = 0 AND s.INDEX_NAME <> 'uk_opd_hospital_case_id'
    AND (SELECT COUNT(*) FROM information_schema.STATISTICS c WHERE c.TABLE_SCHEMA = s.TABLE_SCHEMA
         AND c.TABLE_NAME = s.TABLE_NAME AND c.INDEX_NAME = s.INDEX_NAME) = 1
  LIMIT 1);
SET @sql := IF(@idx IS NULL, 'SELECT 1', CONCAT('ALTER TABLE opd DROP INDEX `', @idx, '`'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF((SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'opd' AND INDEX_NAME = 'uk_opd_hospital_case_id') > 0,
  'SELECT 1', 'ALTER TABLE opd ADD UNIQUE KEY uk_opd_hospital_case_id (hospital_id, case_id)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
