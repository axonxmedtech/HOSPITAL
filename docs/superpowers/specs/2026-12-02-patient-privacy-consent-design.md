# Patient privacy notice & consent (DPDP Phase 2) — proposal

Date: 2026-12-02 · Branch: `feat/patient-consent` (from `feat/legal-acceptance`)

## Goal

The facility (Data Fiduciary) gives every patient a privacy notice and records the patient's
consent (DPDP Act s.5–6; Rules r.3). Each patient carries a consent record: which notice version,
how consent was given, by whom (patient or guardian), when, recorded by which staff member.
Consent can be withdrawn; care records are still kept (medical-records law), and the withdrawal is
visible on the patient.

Never blocks care: a medical emergency is a legitimate use without consent (s.7(d)), so the desk
can register with "Emergency — consent to be taken later" and the patient is flagged until it is.

## Audit — reused

| Need                                           | Reused                                                                                      |
| ---------------------------------------------- | ------------------------------------------------------------------------------------------- |
| The one place a patient is created             | `PatientRegistrar.persistNewPatient` (desk form, appointment booking, import)               |
| Desk registration UI                           | `PatientModal` / `PatientFormFields`                                                        |
| Versioned, frozen-on-publish text with SHA-256 | Pattern + helpers from Phase 1 (`LegalDocumentService.sha256`)                              |
| Facility settings                              | `hospital_settings` (+ admin Settings grid card)                                            |
| Bilingual print                                | `ClinicalPdfService` fonts (Devanagari present) + consultation languages EN / EN_HI / EN_MR |
| Patient history views                          | Patient File (`PatientFileService`)                                                         |
| Audit / IP                                     | `AuditLogService`, `ClientIp`                                                               |
| Child detection                                | `Patient.dateOfBirth` (< 18 years)                                                          |

## Design

**Facility notice (per facility, versioned):** `patient_privacy_notices` — `hospital_id`,
`version`, `language` set, `content_en`, `content_hi`, `content_mr`, `content_hash`, status
DRAFT/PUBLISHED/RETIRED. First use seeds a draft from a built-in template filled with the facility
name, address and grievance officer. Admin edits → publishes (frozen).

**Grievance officer (needed in the notice):** `hospital_settings.grievance_officer_name / _email /
_phone` — admin Settings card "Patient Privacy".

**Consent records (append-only history):** `patient_consents` — `hospital_id`, `patient_id`,
`notice_id`, `notice_version`, `content_hash`, `status` GIVEN / EMERGENCY_PENDING / WITHDRAWN,
`given_by` PATIENT / GUARDIAN, `guardian_name`, `guardian_relation`, `method` (desk verbal /
signed paper / tablet), `language`, `recorded_by`, `recorded_at`, `ip_address`, `note`.
The patient's current state = latest row. Nothing is overwritten.

**Registration:** the patient form gets a "Privacy notice" step: show/print notice in the patient's
language → choose "Consent given" (patient / guardian — guardian fields required if under 18) or
"Emergency — take consent later". Server checks the choice in `PatientRegistrar` path
(desk + appointment booking). Import: records "Imported — not recorded".

**Afterwards:** a badge on the patient (Consent pending / Withdrawn); "Record consent" and
"Withdraw consent" actions (reception / admin / doctor); history in Patient File; printable
notice + consent slip (PDF) for signature.

**Not module-gated** (hospital + clinic). Pharmacy excluded (no patient register).

## Files (expected)

Backend new: `entity/PatientPrivacyNotice`, `entity/PatientConsent`, repos,
`service/hospital/privacy/PatientNoticeService`, `PatientConsentService`, `PatientNoticeTemplate`,
`controller/hospital/PatientPrivacyController`, PDF method in `ClinicalPdfService`, migration V53.
Backend modified: `PatientService.addPatient` / `PatientRequest` (consent fields),
`AppointmentService` (walk-in consent), `ImportedPatientWriter` (no-consent marker),
`HospitalSetting` (grievance officer), `PatientFileService` (consent history), `ControllerModules`,
`ClinicPharmacyIsolationTest`, `TenantTables`, `schema-full.sql`, `DatabaseMigrationRunner`.
Frontend: consent step in `PatientModal`, `components/privacy/*` (notice viewer, consent dialog,
badge), admin Settings "Patient Privacy" card (grievance officer + notice editor), Patient File tab.

## Risks

- Slowing the front desk: one extra choice per new patient; default language from the facility.
- Translations (Hindi/Marathi) must be checked by a native speaker and counsel.
- Appointment booking creates patients on the fly: needs the same choice or it records
  EMERGENCY_PENDING-style "pending".
- No change to security config, tenancy or IPD sequencing expected.
