# Legal documents — DRAFTS for counsel

**Status: DRAFT. Not legal advice. Do not publish until an Indian lawyer (privacy / IT law) has
reviewed and approved each document.** Written 2026-12-02 against the DPDP Act 2023, the DPDP Rules
2025 (core duties in force 13 May 2027), the IT Act 2000 + SPDI Rules 2011 (in force now) and the
CERT-In Directions 2022.

| File                              | In the product as           | Who accepts                                          |
| --------------------------------- | --------------------------- | ---------------------------------------------------- |
| `01-terms-of-service.md`          | `TERMS_OF_SERVICE`          | Facility admin, for the facility                     |
| `02-data-processing-agreement.md` | `DATA_PROCESSING_AGREEMENT` | Facility admin, for the facility                     |
| `03-acceptable-use-policy.md`     | `ACCEPTABLE_USE_POLICY`     | Facility admin, for the facility                     |
| `04-staff-terms-of-use.md`        | `STAFF_TERMS`               | Every staff login                                    |
| `05-privacy-policy.md`            | `PRIVACY_POLICY`            | Every staff login; public at `/legal/privacy-policy` |
| `06-sub-processors.md`            | `SUB_PROCESSORS`            | Nobody (public list)                                 |

## Before publishing — fill every placeholder

`[COMPANY LEGAL NAME]`, `[CIN]`, `[REGISTERED ADDRESS]`, `[GRIEVANCE OFFICER NAME]`,
`[GRIEVANCE EMAIL]`, `[SUPPORT EMAIL]`, `[CITY]` (courts), `[EFFECTIVE DATE]`, and every
`[CONFIRM: ...]` note (e.g. the Hostinger data-centre location).

## Questions for counsel

1. Liability cap and indemnities (Terms §10, DPA §12) — commercial choice.
2. Breach notice to the facility within **24 hours** (DPA §8) — leaves the facility time for the
   Board's 72-hour report; confirm we can meet it operationally (see breach runbook, Phase 4).
3. Retention after exit (DPA §11): monthly encrypted backups expire after 400 days; audit logs,
   patient-access logs and legal acceptances are kept as evidence. Confirm this is acceptable and
   correctly disclosed.
4. Whether clickwrap + typed name/designation is sufficient for the facility contract, or whether
   larger clients need a signed (e-sign / Aadhaar eSign) counterpart.
5. Whether the patient-facing notice (Phase 2) should ship as a template the facility adopts.

## How to publish (after approval)

Platform → **Legal** → New draft → choose the type → paste the approved text → Save draft →
Publish. Publishing freezes the text (SHA-256 recorded) and asks everyone it applies to to accept
it before they can save changes. To change a document, publish a new version with a "what changed"
note; everyone re-accepts.
