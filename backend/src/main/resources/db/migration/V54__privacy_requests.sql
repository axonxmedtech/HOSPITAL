-- Patients' rights requests and grievances (DPDP Phase 3): access, correction, erasure, nomination
-- and grievances, each with a due date and a written outcome, plus an append-only history.
--
-- Additive only. Idempotent: DatabaseMigrationRunner.ensurePrivacyRequestTables does the same on
-- non-Flyway (dev) profiles. Must run after V53.
CREATE TABLE IF NOT EXISTS privacy_requests (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  patient_id BIGINT NULL,
  request_type VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  requester_name VARCHAR(120) NOT NULL,
  requester_relation VARCHAR(60) NULL,
  requester_contact VARCHAR(120) NULL,
  details VARCHAR(2000) NOT NULL,
  nominee_name VARCHAR(120) NULL,
  nominee_relation VARCHAR(60) NULL,
  nominee_contact VARCHAR(120) NULL,
  received_at DATETIME(6) NOT NULL,
  due_at DATETIME(6) NOT NULL,
  resolution VARCHAR(2000) NULL,
  closed_by VARCHAR(255) NULL,
  closed_at DATETIME(6) NULL,
  created_by VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_privacy_requests_hospital_status (hospital_id, status, due_at),
  KEY idx_privacy_requests_patient (hospital_id, patient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS privacy_request_events (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  request_id BIGINT NOT NULL,
  from_status VARCHAR(20) NULL,
  to_status VARCHAR(20) NOT NULL,
  note VARCHAR(2000) NULL,
  performed_by VARCHAR(255) NULL,
  performed_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_privacy_request_events_request (hospital_id, request_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
