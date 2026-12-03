-- Breach register (DPDP Phase 4): security incidents (hospital_id NULL = AxonX's own; set = the
-- facility's own), their append-only history, and the notices AxonX sent each facility.
--
-- Additive only. Idempotent: DatabaseMigrationRunner.ensureSecurityIncidentTables does the same on
-- non-Flyway (dev) profiles. Must run after V54.
CREATE TABLE IF NOT EXISTS security_incidents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NULL,
  title VARCHAR(200) NOT NULL,
  description VARCHAR(4000) NOT NULL,
  severity VARCHAR(10) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  detected_at DATETIME(6) NOT NULL,
  personal_data_affected BIT(1) NOT NULL DEFAULT b'0',
  data_categories VARCHAR(500) NULL,
  affected_count INT NULL,
  cert_in_required BIT(1) NOT NULL DEFAULT b'0',
  cert_in_reported_at DATETIME(6) NULL,
  cert_in_reference VARCHAR(120) NULL,
  board_reported_at DATETIME(6) NULL,
  board_reference VARCHAR(120) NULL,
  principals_notified_at DATETIME(6) NULL,
  principals_note VARCHAR(1000) NULL,
  root_cause VARCHAR(4000) NULL,
  remediation VARCHAR(4000) NULL,
  created_by VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL,
  closed_by VARCHAR(255) NULL,
  closed_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  KEY idx_security_incidents_owner (hospital_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS security_incident_events (
  id BIGINT NOT NULL AUTO_INCREMENT,
  incident_id BIGINT NOT NULL,
  hospital_id BIGINT NULL,
  event_type VARCHAR(40) NOT NULL,
  note VARCHAR(4000) NULL,
  performed_by VARCHAR(255) NULL,
  performed_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_security_incident_events (incident_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS incident_facility_notices (
  id BIGINT NOT NULL AUTO_INCREMENT,
  incident_id BIGINT NOT NULL,
  hospital_id BIGINT NOT NULL,
  message VARCHAR(4000) NOT NULL,
  notified_by VARCHAR(255) NULL,
  notified_at DATETIME(6) NOT NULL,
  acknowledged_by VARCHAR(255) NULL,
  acknowledged_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_incident_facility (incident_id, hospital_id),
  KEY idx_incident_notices_hospital (hospital_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Which compliance deadline alert was already sent (once per stage), so the hourly job never
-- repeats itself. Bookkeeping only; purged with the facility.
CREATE TABLE IF NOT EXISTS deadline_alerts (
  id BIGINT NOT NULL AUTO_INCREMENT,
  hospital_id BIGINT NOT NULL,
  kind VARCHAR(30) NOT NULL,
  ref_id BIGINT NOT NULL,
  stage VARCHAR(20) NOT NULL,
  sent_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_deadline_alert (kind, ref_id, stage),
  KEY idx_deadline_alerts_hospital (hospital_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
