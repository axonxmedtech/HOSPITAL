# Security incident & personal-data breach runbook

Who: whoever notices first starts it; the **incident lead** (AxonX: CTO / on-call; facility: its
administrator) owns it until closed. Record everything in the in-app register — it timestamps each
step and is the evidence regulators ask for.

## The clocks (start when the incident is _noticed_)

| Deadline          | What                                                                                                             | Who                                              | Where                                                                   |
| ----------------- | ---------------------------------------------------------------------------------------------------------------- | ------------------------------------------------ | ----------------------------------------------------------------------- |
| **6 hours**       | Report a cyber incident to **CERT-In** (incident@cert-in.org.in, form at cert-in.org.in)                         | AxonX                                            | Platform → Incidents → "Reported to CERT-In"                            |
| **24 hours**      | Tell **each affected facility** (DPA §8)                                                                         | AxonX                                            | Platform → Incidents → "Tell affected facilities"                       |
| **72 hours**      | Detailed report to the **Data Protection Board of India** (DPDP Rules r.7)                                       | the facility (data fiduciary), with AxonX's help | Settings → Security Incidents → "Reported to the Data Protection Board" |
| **without delay** | Tell **affected patients** what happened, the likely impact, what is done, what they can do, and whom to contact | the facility                                     | "Told the affected patients"                                            |

Late is still better than never: record the real time; the register marks it _done late_.

## Step by step

1. **Record it** (Platform → Incidents → Record an incident; a facility: Settings → Security
   Incidents). Title, what happened, when noticed, severity, which data, roughly how many people.
2. **Contain.** Revoke leaked credentials/keys, block the account or IP, take the affected component
   offline, preserve evidence (do not delete logs; `journalctl`, nginx logs, `audit_logs`,
   `patient_access_logs`). Set status **Contained**.
3. **CERT-In (≤ 6 h, AxonX).** Even if facts are incomplete — send what is known and update later.
   Record the time and their acknowledgement number.
4. **Facilities (≤ 24 h, AxonX).** "Tell affected facilities": choose them, write what happened, what
   data, what AxonX did, what they should do. Each admin gets an in-app alert and must acknowledge.
5. **Board + patients (≤ 72 h, facility).** The facility reports to the Data Protection Board and
   informs patients; AxonX supplies facts (scope, timeline, measures). Record both.
6. **Fix and learn.** Write the root cause and what was done; status **Resolved**, then **Closed**
   (closing requires both).

## Evidence that exists already

- `audit_logs` — every change, with user, role, IP and time (never purged).
- `patient_access_logs` — who opened, printed or downloaded which patient's record.
- System logs — journald + nginx, kept 400 days once `scripts/ops/log-retention.sh apply` has run
  on the server (CERT-In needs 180 days).
- Encrypted backups and point-in-time recovery — `docs/database/`.

## Templates

**To CERT-In (first report):** organisation, contact, time noticed, type of incident, systems
affected (hostname/IP), symptoms, what was done so far, whether personal data is involved.

**To a facility:** "On <date/time> we noticed <what>. It may affect <data> of your patients
(about <n> people). We have <actions>. Please <what they should do>. As data fiduciary you may need
to report to the Data Protection Board within 72 hours of today; we will send you the details you
need. Contact: <name, phone, email>."

**To patients (facility):** what happened, what data, what the facility and AxonX did, what the
patient can do (e.g. watch for calls asking for OTPs), and the grievance officer's contact.

## Exit export (not an incident, but related)

Platform → Hospitals → ⋯ → **Export all data** gives a ZIP of every table for that facility
(passwords and tokens left out, uploaded documents included under `documents/`; reason required and audited). Use it when a client leaves (DPA §11)
or asks for a copy of its data.
