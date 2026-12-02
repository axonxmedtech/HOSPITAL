# Patient rights requests & grievances (DPDP Phase 3) — proposal

Date: 2026-12-02 · Branch: `feat/privacy-requests` (from `feat/patient-consent`)

## Goal

A facility can show it handles every patient's DPDP request on time and on record:
access (summary of their data), correction, erasure, nomination of someone to act for them, and
grievances. Each request has a due date, an owner, an outcome and an append-only history.
DPDP Act s.11–14; DPDP Rules r.14 (grievances answered within 90 days — confirm with counsel).

## Decisions (owner delegated)

- **A tracker, not an auto-eraser.** Patient, clinical and billing rows are never hard-deleted
  (`NoHardDeleteOfPatientDataTest`; medical-records retention law). An erasure request is decided
  by the admin: rejected with the legal retention reason, or completed with a note of what was
  removed (e.g. an email address no longer needed). Access → print the Patient File; correction →
  edit the patient (audited). The request records the outcome either way.
- **Who:** reception, doctor or admin log a request (from Patient File → Privacy); the admin
  (grievance officer role) works and closes it. Grievances may come from someone who is not a
  registered patient (patient optional).
- **Due date:** received + 90 days; overdue highlighted. No email/SMS (none exists).
- **Nominee:** a completed NOMINATION request is the patient's current nominee (shown on the
  patient). No separate nominee table.

## Design

`privacy_requests` — hospital_id, patient_id (nullable), type ACCESS / CORRECTION / ERASURE /
NOMINATION / GRIEVANCE, status OPEN → IN_PROGRESS → COMPLETED | REJECTED (final), requester name /
relation / contact, details, nominee name / relation / contact (NOMINATION), received_at, due_at,
resolution, closed_by/at, created_by/at.
`privacy_request_events` — append-only status history (from, to, note, by, at).

API (`PrivacyRequestController`, hospital + clinic, not module-gated):

- `POST /hospital/privacy/requests` (admin, reception, doctor)
- `GET /hospital/privacy/requests?view=OPEN|OVERDUE|CLOSED|ALL&type=&page&size` (admin, paged, `Pages.cap`)
- `GET /hospital/privacy/requests/{id}` (admin) — with events
- `POST /hospital/privacy/requests/{id}/status` (admin) — `{status, note}`; COMPLETED/REJECTED need a note
- `GET /hospital/patients/{id}/privacy-requests` (admin, reception, doctor) — requests + current nominee

Frontend: Patient File → Privacy consent tab gains "Rights requests" (log + list + nominee);
admin Settings tile "Privacy Requests" (queue with due dates, detail, actions).

## Files

New: `entity/PrivacyRequest`, `entity/PrivacyRequestEvent`, repos, `service/hospital/privacy/PrivacyRequestService`,
`controller/hospital/PrivacyRequestController`, V54 migration, tests, `components/privacy/PatientRightsPanel`,
`pages/hospital/PrivacyRequestsCard`.
Modified: `ControllerModules`, `ClinicPharmacyIsolationTest`, `TenantTables`, `DatabaseMigrationRunner`,
`schema-full.sql`, `PatientFile.jsx`, `HospitalAdminDashboard.jsx` (Settings tile), `privacyService.js`, CLAUDE.md.

## Risks

- None to security/tenancy config. All lookups scoped to the caller's hospital
  (`findByIdAndHospitalId`).
