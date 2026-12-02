# Legal documents & digital acceptance (DPDP Phase 1) — proposal

Date: 2026-12-02 · Branch: `feat/legal-acceptance` (from `staging`)

## Goal

Every client facility accepts the contract pack (Terms of Service, Data Processing Agreement,
Acceptable Use Policy) and every staff user accepts the Staff Terms of Use and the Privacy Policy.
Each acceptance is recorded as **evidence**: who, which facility, which exact document version
(SHA-256 of its text), when, from which IP and browser. The public can read the current Privacy
Policy, Terms and sub-processor list without logging in.

Legal basis: an electronic "I agree" with a record is a valid contract under IT Act s.10A; the
DPA is the "valid contract" DPDP Act s.8(2) requires between a Data Fiduciary (the hospital) and
its Data Processor (us). Text of the documents: drafts in `docs/legal/` for counsel to finalise.

## Audit — what is reused

| Need                                     | Reused                                                                                  |
| ---------------------------------------- | --------------------------------------------------------------------------------------- |
| Blocking writes until a condition is met | Pattern of `security/TenantAccessGuardFilter` (writes refused, reads open, JSON `code`) |
| Frontend reaction to a gate code         | `services/apiService.js` already maps `DEMO_ENDED` / `PLAN_EXPIRED` codes               |
| Audit                                    | `AuditLogService.logAction` (best-effort)                                               |
| Client IP                                | `util/ClientIp`                                                                         |
| Caller identity                          | `SecurityContextHelper` (user id, role, email, hospital id)                             |
| Migrations                               | `DatabaseMigrationRunner.ensureXxxTable()` + `setup/schema-full.sql`                    |
| Paging                                   | `util/Pages.cap`                                                                        |
| Platform UI shell                        | `PlatformDashboard` tab list (new top-level "Legal" tab)                                |

Nothing similar exists today: no terms/consent/acceptance tables, no public legal pages.

## Design

**Tables (new, append-only history):**

- `legal_documents` — `doc_type`, `version` (1,2,3… per type), `title`, `content`, `content_hash`,
  `status` DRAFT → PUBLISHED → RETIRED, `change_summary`, created/published by + at.
  A published text is never edited; a change is a new version. Publishing retires the previous one.
  Platform-wide (no `hospital_id`): the same contract applies to every client.
- `legal_acceptances` — `document_id`, `doc_type`, `doc_version`, `content_hash`, `hospital_id`,
  `user_id`, `user_email`, `user_role`, `on_behalf_of_facility`, `signatory_name`,
  `signatory_designation`, `ip_address`, `user_agent`, `accepted_at`. Unique
  (`document_id`, `user_id`). Never updated or deleted; retained on facility purge (evidence).

**Document types and who accepts:**

| Type                                                                     | Audience | Accepted by                                                                    |
| ------------------------------------------------------------------------ | -------- | ------------------------------------------------------------------------------ |
| `TERMS_OF_SERVICE`, `DATA_PROCESSING_AGREEMENT`, `ACCEPTABLE_USE_POLICY` | FACILITY | a facility admin, once per facility per version, with typed name + designation |
| `STAFF_TERMS`, `PRIVACY_POLICY`                                          | USER     | every staff login, once per version                                            |
| `SUB_PROCESSORS`                                                         | PUBLIC   | nobody (published list only)                                                   |

A type with nothing published requires nothing, so **deploying changes nothing** until the Super
Admin publishes the documents.

**Gate:** `security/LegalAcceptanceGuardFilter` (after the JWT filter, like the tenant guard).
For a tenant user with outstanding documents, every **write** answers 403
`code: LEGAL_ACCEPTANCE_REQUIRED`, except the legal endpoints, login/logout/profile, tickets,
notifications and help. Reads stay open (records remain viewable). Facility documents block only the
facility admin; staff are blocked only by their own user documents — so staff work is never held
hostage by an admin who has not logged in. Result cached per user in memory (single instance by
design), cleared on publish/accept.

**Endpoints:**

- `GET  /hospital|clinic|pharmacy/legal/pending` — my outstanding documents (with text).
- `POST /hospital|clinic|pharmacy/legal/accept` — `{documentIds, agreed:true, signatoryName?, signatoryDesignation?}`.
- `GET  /hospital|clinic|pharmacy/legal/acceptances` — admin: own facility's acceptance record (paged).
- `GET  /api/public/legal/{type}` — current published text of a public type (no login).
- `/platform/legal/documents` — list / create draft / edit draft / publish; `/platform/legal/status` — per-facility acceptance overview.

**Frontend:** `components/legal/LegalAcceptanceGate` (full-screen modal after login, also opened
by the 403 code), public page `/legal/:type` + footer links on the login pages, platform "Legal"
tab (documents + facility status), admin Settings card "Legal & agreements" (what we accepted, when,
by whom; print).

## Security-sensitive touch points (need owner approval — CLAUDE.md scope rule)

1. `SecurityConfig`: `permitAll` for `GET /api/public/legal/**` (read-only, published text only).
2. `SecurityConfig`: register `LegalAcceptanceGuardFilter` after `JwtAuthenticationFilter`.

No change to JWT, roles, tenancy resolution or existing filters.

## Files

New backend: `entity/LegalDocument`, `entity/LegalAcceptance`, two repositories,
`service/legal/LegalDocumentService`, `service/legal/LegalAcceptanceService`,
`controller/platform/PlatformLegalController`, `controller/hospital/LegalAcceptanceController`,
`controller/publicapi/PublicLegalController`, `security/LegalAcceptanceGuardFilter`, tests.
Modified backend: `SecurityConfig`, `DatabaseMigrationRunner`, `ControllerModules`,
`ClinicPharmacyIsolationTest` (new aliased controller), `setup/schema-full.sql`, the facility purge
keep-list (acceptances retained).
New frontend: `components/legal/*`, `pages/public/LegalPage`, `pages/platform/LegalTab`,
`pages/hospital/LegalAgreementsCard`. Modified: `App.jsx` (route), `apiService.js` (code),
login pages (footer links), `PlatformDashboard`, admin Settings.
Docs: `docs/legal/*.md` drafts, `CLAUDE.md` section.

## Risks

- **Lock-out:** a bug in the gate could block writes. Mitigated: no published doc ⇒ no gate; reads
  never gated; tickets always allowed; unit tests on the rule.
- **Legal text quality:** drafts only. Counsel must review before publishing.
- **Not in this phase:** OTP confirmation of the signatory, patient consent (Phase 2), rights
  requests (Phase 3), breach register (Phase 4).
