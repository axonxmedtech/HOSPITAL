# Breach handling, exit export & log retention (DPDP Phase 4) — proposal

Date: 2026-12-02 · Branch: `feat/incident-register` (from `feat/privacy-requests`)

## Goal

Be able to prove, under time pressure, that a personal-data breach was handled within the legal
clocks, and honour the exit promise in the DPA.

| Clock                                               | Who                  | Source                  |
| --------------------------------------------------- | -------------------- | ----------------------- |
| 6 h — report a cyber incident to CERT-In            | AxonX (us)           | CERT-In Directions 2022 |
| 24 h — tell each affected facility                  | AxonX → facility     | our DPA §8              |
| 72 h — detailed report to the Data Protection Board | facility (fiduciary) | DPDP Rules r.7          |
| without delay — tell affected people                | facility             | DPDP Rules r.7          |

## Decisions (owner delegated "do what is ideal")

1. **One incident register, two owners.** `security_incidents.hospital_id` NULL = an AxonX
   (platform) incident, worked by the Super Admin; set = the facility's own incident (lost paper
   file, staff misuse), worked by its admin. Same screens, deadlines chosen by owner.
2. **Facility notices.** From a platform incident the Super Admin notifies selected facilities;
   each gets an `incident_facility_notices` row + an in-app notification to its admins, and
   acknowledges it. Proves the 24 h promise.
3. **History is append-only** (`security_incident_events`): every status change, report and note.
4. **Exit export** (Super Admin, reason required, audited): one ZIP of CSVs of every tenant table
   for that facility, driven by the `TenantTables` registry (the same one the purge uses, so it
   cannot miss a table that has a `hospital_id`), secrets columns excluded, plus a README with row
   counts. Uploaded document files are listed, not embedded (size).
5. **Logs:** the app logs to journald, Nginx to /var/log/nginx — server config, not code.
   Ship `scripts/ops/log-retention.sh` (journald 400 days, nginx logrotate 400 days, `--check`
   prints the oldest entry) + `docs/security/INCIDENT_RESPONSE.md` runbook. Running it on the VPS
   is an ops step.

## Files

New: entities `SecurityIncident`, `SecurityIncidentEvent`, `IncidentFacilityNotice`, repos,
`service/security/IncidentService`, `service/platform/FacilityDataExportService`,
`controller/platform/PlatformIncidentController`, `controller/platform/PlatformDataExportController`,
`controller/hospital/HospitalIncidentController`, V55 migration, tests;
frontend `components/incidents/*`, Platform "Incidents" tab, admin Settings "Security Incidents",
export button on the platform facility details; `scripts/ops/log-retention.sh`,
`docs/security/INCIDENT_RESPONSE.md`.
Modified: `ControllerModules`, `ClinicPharmacyIsolationTest`, `TenantTables`,
`DatabaseMigrationRunner`, `schema-full.sql`, `PlatformDashboard`, `HospitalAdminDashboard`, CLAUDE.md.

## Risks

- The export is the most sensitive endpoint in the system: Super Admin only (`/platform/**`),
  reason mandatory, audit row written **before** streaming, table names only from the static
  registry (no SQL from input).
- No security config, tenancy or IPD changes.
