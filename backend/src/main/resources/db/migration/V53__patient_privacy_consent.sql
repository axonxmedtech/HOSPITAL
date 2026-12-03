-- Patient privacy notice and consent (DPDP Phase 2). Per facility: a versioned notice (EN/HI/MR,
-- frozen on publish), the grievance officer, and an append-only consent history per patient.
--
-- Additive only. Idempotent: DatabaseMigrationRunner.ensurePatientPrivacyTables does the same on
-- non-Flyway (dev) profiles. Must run after V52.
CREATE TABLE IF NOT EXISTS patient_privacy_notices (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  version INT NOT NULL,
  content_en LONGTEXT NOT NULL,
  content_hi LONGTEXT NULL,
  content_mr LONGTEXT NULL,
  content_hash VARCHAR(64) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  change_summary VARCHAR(500) NULL,
  created_by VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL,
  published_by VARCHAR(255) NULL,
  published_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_patient_notice_hospital_version (hospital_id, version),
  KEY idx_patient_notice_hospital_status (hospital_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS patient_consents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  patient_id BIGINT NOT NULL,
  notice_id BIGINT NULL,
  notice_version INT NULL,
  content_hash VARCHAR(64) NULL,
  status VARCHAR(20) NOT NULL,
  given_by VARCHAR(20) NULL,
  guardian_name VARCHAR(120) NULL,
  guardian_relation VARCHAR(60) NULL,
  method VARCHAR(20) NULL,
  language VARCHAR(5) NULL,
  note VARCHAR(500) NULL,
  recorded_by VARCHAR(255) NULL,
  recorded_by_role VARCHAR(40) NULL,
  ip_address VARCHAR(45) NULL,
  recorded_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_patient_consents_patient (hospital_id, patient_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS hospital_privacy_settings (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  grievance_officer_name VARCHAR(120) NULL,
  grievance_officer_email VARCHAR(255) NULL,
  grievance_officer_phone VARCHAR(30) NULL,
  updated_by VARCHAR(255) NULL,
  updated_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_hospital_privacy_settings (hospital_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
