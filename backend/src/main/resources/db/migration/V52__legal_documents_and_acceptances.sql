-- Legal documents (Terms of Service, DPA, Privacy Policy, ...) and the evidence that each facility
-- and staff user accepted a specific version. legal_documents is platform-wide (no hospital_id);
-- a published row's text is frozen and identified by content_hash (SHA-256). legal_acceptances is
-- append-only and retained when a facility is purged (TenantTables).
--
-- Additive only. Idempotent: DatabaseMigrationRunner.ensureLegalTables does the same on non-Flyway
-- (dev) profiles. Numbered V52 because V51 is taken by feat/per-hospital-numbers.
CREATE TABLE IF NOT EXISTS legal_documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  doc_type VARCHAR(40) NOT NULL,
  version INT NOT NULL,
  title VARCHAR(200) NOT NULL,
  content LONGTEXT NOT NULL,
  content_hash VARCHAR(64) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  change_summary VARCHAR(500) NULL,
  created_by VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL,
  published_by VARCHAR(255) NULL,
  published_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_legal_documents_type_version (doc_type, version),
  KEY idx_legal_documents_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS legal_acceptances (
  id BIGINT NOT NULL AUTO_INCREMENT,
  document_id BIGINT NOT NULL,
  doc_type VARCHAR(40) NOT NULL,
  doc_version INT NOT NULL,
  content_hash VARCHAR(64) NOT NULL,
  hospital_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  user_email VARCHAR(255) NULL,
  user_role VARCHAR(40) NULL,
  on_behalf_of_facility BIT(1) NOT NULL DEFAULT b'0',
  signatory_name VARCHAR(120) NULL,
  signatory_designation VARCHAR(120) NULL,
  ip_address VARCHAR(45) NULL,
  user_agent VARCHAR(500) NULL,
  accepted_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_legal_acceptance_doc_user (document_id, user_id),
  KEY idx_legal_acceptance_hospital (hospital_id, document_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
