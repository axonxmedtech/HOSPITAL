# Full product audit — hospital & clinic (2 Dec 2026)

Branch audited: `feat/incident-register` (bdca2fa4). **Nothing was fixed.** This document lists what was
found and proposes the order to fix it in.

## How it was audited

- Ran the real product locally (backend + frontend, throwaway MySQL and Redis) with a fresh
  hospital (all 11 modules) and a fresh clinic (all 6 clinic modules).
- Created the full staff of each: admin, doctor, receptionist, pharmacist, nurse in-charge, staff
  nurse, ICU nurse, OT in-charge. Added 12 patients, 12 OPD visits, 1 completed consultation with a
  prescription, 3 IPD admissions (1 in ICU), an advance and a discharge plan.
- A browser robot logged in as **every role of both facility types plus Super Admin** (11 logins),
  opened **every sidebar tab** (184 screens), took desktop (1440 px) and phone (390 px)
  screenshots, and measured buttons: size, height mismatch, vertical misalignment, overlap, text
  wrapping, clipped text, and missing labels. It also captured console errors and failed API calls.
  Every screenshot was then reviewed by eye.
- Walked key flows by hand: doctor consultation, prescription, IPD case, ward round, discharge
  checkout, patient file.
- API probes: a role-permission matrix (6 roles × 22 endpoints), cross-facility isolation (clinic
  users against hospital records), and the discharge rules.
- Code scans: ESLint (317 warnings), risky patterns (401 misuse, native browser pop-ups, money in
  `Double`, server time zone, empty `catch`, single-result lookups on keys that are not unique).

**Severity:** 🔴 Critical (wrong data or broken workflow) · 🟠 High · 🟡 Medium · ⚪ Low / cosmetic.

**What passed:**

- Role permissions: no role could read admin data.
- Cross-facility isolation: every request for another facility's patient, visit, bill, consent or
  file returned 404, and writes were refused.
- The doctor consultation flow works end to end.
- No `window.location.href` navigation and no `console.log` in the frontend.

---

## Phase 1 — Critical correctness and money (do first)

| #    | Sev | Finding                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | Evidence / where                                                                                                                                                                                                                                  |
| ---- | --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1.1  | 🔴  | **Printing an OPD visit fails with a server error once the patient is admitted from that visit.** The IPD bill stores the same `opd_id` as the OPD bill, so the lookup that expects one bill finds two (`NonUniqueResultException`). Affected: case paper / prescription / bill print (`GET /hospital/opd/{id}/documents/pdf`) and the medicines PDF (`GET /hospital/patients/opd/{id}/medicines/pdf`). Reproduced: OPD-1 → 500, OPD-2 → 200.                                              | `BillingRepository.findByOpdId` (l.128) used in `OpdController.java:261` and `PatientService.java:1123`                                                                                                                                           |
| 1.2  | 🔴  | **Permission and validation errors return 401, and the frontend logs the user out on any 401.** In 61 places, "belongs to another hospital" throws `UnauthorizedException` (→ 401). It should be 404 (do not reveal) or 403. Worst case: in nursing, choosing a "Performed By" nurse who has been deactivated returns 401, and the in-charge is logged out in the middle of charting. 233 `UnauthorizedException` uses in total; many mean "forbidden", not "not logged in".               | `security/PerformingNurseResolver.java:47`; e.g. `MedicationAdministrationService.java:233,492`, `NurseWorkspaceService.java:176`, `HospitalCalendarService.java:242`, `VitalSettingsService.java:156`; `frontend/src/services/apiService.js:151` |
| 1.3  | 🔴  | **The discharge checkout shows contradictory money.** Patient with a ₹1,000 IPD bill, a ₹5,000 advance and an unpaid ₹600 OPD bill. The modal shows "Total bill ₹1,000 · Paid ₹5,000 · **Patient pays now ₹600**" and also "₹4,000 of the advance … goes back to the patient". The ₹600 bill is not listed anywhere, and the advance is not used against it. The cashier collects ₹600 and hands back ₹4,000 instead of refunding ₹3,400.                                                  | `DischargeCheckoutModal`; reproduced with IPD-2                                                                                                                                                                                                   |
| 1.4  | 🔴  | **An advance cannot settle the patient's other open bills.** `confirm-discharge` is refused ("Outstanding balance must be settled: BIL1001 (OPD) ₹600") while ₹4,000 of advance is unused.                                                                                                                                                                                                                                                                                                 | `POST /hospital/ipd/{id}/confirm-discharge`                                                                                                                                                                                                       |
| 1.5  | 🟠  | **Negative balances appear as "₹-3,400" and "₹-4,000".** In the Patient File, "Balance due ₹-3,400"; the bill row shows balance "₹-4,000" next to status "Paid". It should read "Refund due ₹3,400" or "Advance in hand ₹4,000".                                                                                                                                                                                                                                                           | `pages/hospital/PatientFile.jsx`                                                                                                                                                                                                                  |
| 1.6  | 🟠  | **Surgery and theatre charges never reach the bill.** Nothing in the OT services touches billing.                                                                                                                                                                                                                                                                                                                                                                                          | `service/hospital/ot/*`                                                                                                                                                                                                                           |
| 1.7  | 🟠  | **The OT "ward" is counted as an inpatient bed everywhere.** <ul><li>Admin Overview: "0 of **11** usable".</li><li>Nurse in-charge dashboard: "**10** total beds" (so two screens disagree).</li><li>Reception → Beds: lists "OT Theatre 1-B1 · Available", and "Available 8" includes it.</li><li>Wards & Beds: flags the OT ward "UNSTAFFED — No Nurse Incharge assigned".</li><li>The setup checklist still says "Add an operation theatre" although an OT-named ward exists.</li></ul> | Overview, `BedsView`, `WardsAndBeds.jsx`, setup-status                                                                                                                                                                                            |
| 1.8  | 🟡  | **Patient, OPD, doctor and staff numbers run across all customers, not per facility.** The clinic's first patient is **PAT7**, its first visit **OPD-7**, its first doctor **DOC2**. This exposes platform volume to each customer, and the first numbers look wrong. Only IPD numbers are per facility.                                                                                                                                                                                   | `patients.custom_id`, `opd.case_id`, `doctors.custom_id`, receptionist `REC*`                                                                                                                                                                     |
| 1.9  | 🟡  | **Staff ID formats are inconsistent:** receptionist `REC1`, nurse `NRS1`, doctor `DOC1`, but pharmacist / OT in-charge `USR8847` / `USR4592` (random).                                                                                                                                                                                                                                                                                                                                     | staff create services                                                                                                                                                                                                                             |
| 1.10 | 🟡  | **The server time zone is not pinned.** 126 calls to `LocalDate.now()` / `LocalDateTime.now()` use the server default; only JDBC sets `serverTimezone=Asia/Kolkata`. If the VPS runs on UTC: <ul><li>"Today" screens and bed-day charges are wrong between 00:00 and 05:30 IST.</li><li>Daily collection is wrong in the same window.</li></ul> **Check the VPS (`timedatectl`), or set `-Duser.timezone=Asia/Kolkata`.**                                                                  | backend-wide                                                                                                                                                                                                                                      |
| 1.11 | 🟡  | **Fees screen shows ₹0.00 while bills use the default ₹500 + ₹100.** Consultation and case-paper fee inputs show `0.00`, but the setup checklist says OPD bills use ₹500 + ₹100 until the fees are set. The admin sees ₹0 but patients are charged ₹600.                                                                                                                                                                                                                                   | Finance → Fees                                                                                                                                                                                                                                    |

## Phase 2 — Data integrity, API hygiene, security polish

| #    | Sev | Finding                                                                                                                                                                                                                                                                                                                                                                                                                       | Where                                                                                                                                                                                 |
| ---- | --- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 2.1  | 🟡  | **A startup migration points at a table that doesn't exist** (`medicine_purchases`; the real table is `medicine_purchase`). It logs a WARN and is skipped on every start, so the column is never added by the runner.                                                                                                                                                                                                         | `config/DatabaseMigrationRunner.java:289`                                                                                                                                             |
| 2.2  | 🟡  | **Some money fields are stored as `Double`** (`unitPrice`), which invites rounding errors.                                                                                                                                                                                                                                                                                                                                    | `Medicine`, `MedicineStockBatch`, `MedicinePurchase`, `HospitalInventory`, `HospitalInventoryPurchase` (+ their DTOs)                                                                 |
| 2.3  | 🟡  | **Some create endpoints return raw entities, including internals.** <ul><li>Creating a nurse or an OT in-charge returns `tokenVersion`, `loadedPassword`, `loadedRole`, `loadedFromDatabase` and `hospitalId`.</li><li>Creating a hospital returns the whole `Hospital` row (internal `id`, `planName: null`).</li><li>IPD admit returns the entity.</li></ul>                                                                | `NurseController`, `OtInchargeController`, `PlatformHospitalController`, `IpdAdmissionController.admitToIpd`                                                                          |
| 2.4  | 🟡  | **Error responses come in four shapes:** <ul><li>`{success, error}`</li><li>`{success, code, error, message, requestId}`</li><li>`{errors: {field: msg}}` (no `error` field)</li><li>an empty body (e.g. `GET /clinic/opd/1` → 404 with no body)</li></ul>                                                                                                                                                                    | `GlobalExceptionHandler`, `ApiErrors`, controllers                                                                                                                                    |
| 2.5  | ⚪  | **Patient read and edit accept different IDs.** `GET /patients/{publicId}` works, but `PUT /patients/{publicId}` → "Invalid value for 'id'" (the edit needs the numeric id).                                                                                                                                                                                                                                                  | `PatientController.java:73`                                                                                                                                                           |
| 2.6  | ⚪  | **A clinic sees hospital wording in an error:** "That doctor is not available in this hospital".                                                                                                                                                                                                                                                                                                                              | OPD create                                                                                                                                                                            |
| 2.7  | ⚪  | **The JWT travels in the WebSocket URL** (`?token=`). It shows in the browser console when a socket closes early and lands in proxy access logs.                                                                                                                                                                                                                                                                              | `frontend/src/hooks/useWebSocket.js:58`                                                                                                                                               |
| 2.8  | 🟡  | **Native browser pop-ups are used instead of the app dialog:** <ul><li>The pharmacy branch **password** is typed into `window.prompt` (plain text, unmasked).</li><li>The UPI reference is entered in `window.prompt`.</li><li>Preset names are entered in `window.prompt`.</li><li>Plan delete and inventory item delete use `window.confirm`; one place uses `alert`.</li></ul>                                             | `HospitalAdminDashboard.jsx:10325`, `DoctorDashboard.jsx:917`, `ConsultationModal.jsx:660,681`, `PlansTab.jsx:200`, `PlatformInventoryItemsTab.jsx:108`, `PlatformDashboard.jsx:3477` |
| 2.9  | ⚪  | **13 empty `catch {}` blocks hide failures.**                                                                                                                                                                                                                                                                                                                                                                                 | `DoctorService.java:656,665,677,686`, `BillingService.java:1289`, `IcuStayService.java:301`, `AdmissionFormService.java:124`, …                                                       |
| 2.10 | ⚪  | **36 `react-hooks/exhaustive-deps` warnings risk stale data.** <ul><li>`DoctorDashboard.jsx:429` keeps yesterday's date if the screen is left open past midnight.</li><li>Also `IpdDetails.jsx:374`, `HospitalAdminDashboard.jsx:701,728`, `ReceptionistDashboard.jsx:331`, `NursePatientDetail.jsx:142` (`tabs` re-created every render).</li></ul> Plus 132 unused variables, 84 import-order and 64 fast-refresh warnings. | ESLint                                                                                                                                                                                |
| 2.11 | ⚪  | **Buttons without `type="button"` default to submit.** Pagination (Previous / 1 / Next) and "New OPD Case" render as submit buttons.                                                                                                                                                                                                                                                                                          | `DataTable`, page headers                                                                                                                                                             |
| 2.12 | ⚪  | **A code comment contradicts the code.** It says the IPD number is allocated "with no lock"; the service locks the hospital row.                                                                                                                                                                                                                                                                                              | `IpdAdmissionController.java:44`                                                                                                                                                      |
| 2.13 | ⚪  | **Audit log details show raw ids and `null`:** "Ward MICU incharge null → 1". "Entity type" is blank for every create, and the Reason column mixes "-" and "—".                                                                                                                                                                                                                                                               | Audit Logs                                                                                                                                                                            |

## Phase 3 — Design-system foundation (fixes most UI items at once)

| #   | Sev | Finding                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| --- | --- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 3.1 | 🟠  | **There is no shared button in practice.** `components/Button.jsx` is used by 8 files; **990** hand-styled `<button>` elements exist. As a result: <ul><li>**Five "primary" colours:** `bg-gray-900` ×195, `bg-black` ×84, `bg-blue-600` ×38, `bg-sky-700` ×19, `bg-indigo-600` ×10. The green, emerald and teal variants are also used as actions.</li><li>**Heights vary** with `py-1` / `py-1.5` / `py-2` / `py-2.5` / `py-3` and `h-8` / `h-10` / `h-11` / `h-12`.</li></ul> |
| 3.2 | 🟠  | **Page-header toolbar controls have different heights:** search 40 px, segmented toggle 38 px, "Data" 38 px, main button 44 px (Patients, OPD, Appointments, Doctors, Nurses, Billing).                                                                                                                                                                                                                                                                                          |
| 3.3 | 🟡  | **Three page-header styles:** <ul><li>Admin style: title + subtitle.</li><li>Pharmacy and nurse style: "▌Title" plus a "Live Status" or "Off Shift" pill.</li><li>No header at all: Hospital Inventory, Daily Collection, OT Board.</li></ul> Some pages show **two** headers: Fees ("Fees" + "Hospital Fees & Charges"), Reports ("Reports & Analytics" twice).                                                                                                                 |
| 3.4 | 🟡  | **Five date formats:** "2 Dec 2026, 10:02 pm", "02 Dec 2026 09:57:15 PM", "Dec 02, 2026, 10:07 PM", "02 Dec, 10:05 pm", "02/12/2026".                                                                                                                                                                                                                                                                                                                                            |
| 3.5 | 🟡  | **Money formats differ:** "₹0", "₹0.00", "₹1000" (no separator), "₹1,000", "₹-3,400", and Pharmacy Sales "0" with no ₹.                                                                                                                                                                                                                                                                                                                                                          |
| 3.6 | 🟡  | **Raw enum text is shown:** MALE, ADMITTED, PENDING, REGISTERED, ELECTIVE, STAFFED, "Moved To Ipd", "ADMITTED · FORM PENDING".                                                                                                                                                                                                                                                                                                                                                   |
| 3.7 | 🟡  | **Icons are reused or missing.** <ul><li>The same document icon is used for Overview, OPD, Nursing, Presets, Beds, Daily Collection, Manufacturers, every nurse-in-charge item, every staff-nurse item and every OT item.</li><li>All Settings cards use the same gear.</li><li>Emoji are used as icons (🚶 📋 📜 📦 🔔) next to SVG icons.</li></ul>                                                                                                                            |
| 3.8 | ⚪  | **Content width and left offset vary.** Presets, the OT setup card and the Settings grid are narrow and centred; IPD case / Super Admin pages start at 312 px, the rest at 320 px.                                                                                                                                                                                                                                                                                               |
| 3.9 | ⚪  | **Table styles differ:** uppercase small headers (admin, doctor), bold Title Case headers (reception OPD, Hospital Inventory), and some tables have no card border (admin IPD).                                                                                                                                                                                                                                                                                                  |

## Phase 4 — Screen-by-screen UI fixes

### Login (all facility types)

- ⚪ The "Show password" eye is 16 × 16 px and sits on top of the input.
- ⚪ There is no "Nurse in-charge" option in the Department list; the in-charge has to pick "Nurse".

### Hospital admin

- **Overview**
  - 7 KPI tiles in a 6-column grid leave "Pharmacy Sales" alone on a second row.
  - "Hide" is 26 × 16 px.
  - Charts throw `width(-1) height(-1)` warnings (drawn while hidden).
- **Patients**
  - Two "Add Patient" buttons in different colours (blue header, black empty state).
  - The search placeholder is cut off ("…phone or pat").
  - Empty state reads "Add patients to start scheduling appointments".
- **Appointments**
  - Empty state says "No appointment records match your search" with no search entered.
  - "Add Appointment" and "Schedule Appointment" are two names for one action.
  - Only Today / Upcoming; no way to see past dates.
- **OPD**: search placeholder cut off ("…doctor or c").
- **IPD**
  - Toolbar layout differs from every other list (below the title, left-aligned).
  - No "Data" export.
  - The table has no card border.
  - Ward/Bed repeats the ward name ("General Ward A / General Ward A-B2"); bed codes embed the ward name everywhere.
  - Placeholder cut off ("IPD numbe").
- **ICU**
  - "Move patient to ICU" is a smaller, different blue.
  - Nested card inside the page card.
  - Number colours differ per tile.
- **Operation Theatre**
  - Theatre setup appears here and also under Staff › OT Theatres.
  - "+ Add" is 36 px next to 40 px inputs.
  - Developer wording in the copy ("FOOT WARD … only match by chance").
- **Wards & Beds**
  - Card inside card.
  - Three button styles in one row (grey-outline View Beds, blue-outline Edit, solid red Delete).
  - The OT ward is marked UNSTAFFED.
- **Doctors / Pharmacists / Receptionists / Nurses**
  - Row ⋮ buttons have no accessible label.
  - Nurses: no in-charge badge and no phone column.
- **Nurse Tasks**: the empty state has no "New Task" call to action.
- **Calendar**
  - Sits under "Nursing" but covers surgeries and hospital events.
  - Trailing empty days have no grid borders.
  - "+ Add Event" is black.
  - On a phone, Prev/Next wrap to 54 px while Today stays 34 px.
- **Pharmacy (admin)**
  - A different visual language: green gradient hero, dark navy panel, "Command Center", "Enterprise Tax".
  - "Export Tax Ledger CSV" wraps.
- **Hospital Inventory**
  - No page header.
  - Says "active stock items in-clinic" on a hospital (`HospitalInventoryTab.jsx:288`).
  - No "Add item" on Active Stock.
- **Billing**
  - Amounts with no thousands separator.
  - Uppercase status.
  - 8 px expand caret (▸).
  - Empty state "Billing module is active. Records will appear here."
  - No export.
- **Daily Collection**
  - No page header.
  - About 70 px of empty space above the title inside the card.
  - Refunds and advances are not split out.
- **Fees**
  - Full-width black "Edit Standard Fees" next to a small "+ Add Fee".
  - Inputs show 0.00 (see 1.11).
- **Reports & Analytics**
  - Header shown twice.
  - "Print PDF" is indigo.
  - The OPD/IPD trend line stops at September (3 of 6 months drawn).
  - The revenue chart is blank with no "no data" text.
  - X-axis labels bunch up at Nov/Dec.
- **Audit Logs**
  - See 2.13.
  - On a phone the role filter buttons are 34 px but "Pharmacist" drops to 40 px on a new line.
- **Quick Notes / Symptom / Diagnosis presets**
  - "+ Add" wraps.
  - Inputs and selects have no labels.
  - Placeholder "Search **platform** notes…" (`NotePresetsManager.jsx:19`).
- **Settings**
  - Every card has the same gear.
  - Icons sit at different heights in neighbouring cards (Operations vs Sidebar, Vitals vs Ventilator).
- **Support / Help**
  - The sidebar has both "Support" and "Help & Support".
  - The FAQ shows "0 articles · No FAQs yet" while the drawer says "105 answers".
  - The drawer has no backdrop, covers the avatar, and leaves the page clickable.
  - The greeting reads "Hi **Hosp**" (first word of "Hosp Admin").
  - "Raise a support ticket" link is 16 px tall.

### Doctor

- **OPD list**
  - At 1440 px the table sits scrolled sideways, so "CASE ID", the case numbers and "Showing 1–5" are cut off on the left.
  - "CASE ID" and "QUEUE POSITION" headers wrap.
  - Row menu: some items have icons, some don't; mixed casing ("Print Case Paper" / "Change doctor"); "Cancel visit" is not red.
  - The Doctor column is redundant for a doctor.
- **Consultation**
  - Footer has three colours (white / blue-600 / green).
  - After "+ Add Medicine" the added medicine is scrolled out of view.
  - Frequency chips wrap 3 + 1 with "Freq" floating.
  - Duration and Food-timing rows are half-width with an empty gap.
  - The Address value is in a smaller font than the other fields.
  - Preset names and the UPI reference use browser prompts (2.8).
- **IPD case**
  - Header buttons in three colours (black Round mode, indigo Create Surgery Request, amber Plan Discharge).
  - "+ Add Round" is green.
  - Status shows raw ADMITTED.
- **Ward round**
  - Its own date format ("Dec 02, 2026, 10:07 PM").
  - "Order" and "Save & next" use blue-600.

### Receptionist

- **Overview**
  - "Today's Appointments" wraps, so its number sits lower than the other tiles.
  - Queue card is too narrow: names wrap word by word, and the "Position #1" pills wrap.
  - Placeholder cut off ("Search appc").
  - "Add Patient" is black here, blue for the admin.
- **OPD**
  - A different table design from the admin and doctor OPD lists.
  - Case IDs break across lines ("OPD-" / "2").
  - Dates wrap onto 3 lines.
  - **Four row buttons in four styles and heights (28 / 30 / 40 / 40 px):** Print, Prescription, Change doctor, Cancel visit.
  - "Prescription" appears before any consultation.
  - No pagination.
  - The button is labelled "New OPD / Case" here, "New OPD Case" for the doctor, "New OPD" for the admin, and "Add OPD" on Overview.
- **Beds**: lists the OT bed as available (1.7).
- **Operation Theatre**
  - "OT List" is a label styled like a button.
  - KPI cards touch the card edge.
  - No hint that a theatre must be set up first.
- **IPD tabs**: wrap on a phone.

### Discharge and patient file

- **Checkout modal**: see 1.3 / 1.4.
- **Patient File**
  - No sidebar or app header (separate layout).
  - "Moved To Ipd" status text.
  - Ward/bed shows "Bed General Ward A-B1".
  - Negative balances (1.5).

### Nurse in-charge

- **Dashboard**
  - Quick actions in five colours (black, purple, teal, blue, white).
  - "Create Nurse" offered to the in-charge.
  - The bell is an emoji and only nurse roles get one.
  - Bed total disagrees with the admin's (1.7).
- **Due Now**: the ward name is repeated in both the chip and the subtitle.
- **Every sidebar item** uses the same document icon.

### Staff nurse

- **My Patients**
  - The "ADMITTED · FORM PENDING" pill wraps onto 2 lines.
  - Age/Sex wraps ("46 / MALE").
  - "Complete Admission" is blue and "Open" is black.
- The bell's red count badge is clipped.
- Shows "Off Shift" whenever no schedule exists, even while the nurse is working.

### OT in-charge

- The OT Board has no page title.
- All sidebar icons are the same.
- No hint when no theatre exists.

### Pharmacist (hospital and clinic)

- **Billing Counter**
  - Titled "Billing", duplicating the separate "Billing" tab.
  - The **clinic** counter offers "Post to IPD Admission Bill" although clinics have no IPD (`BillingCounterView.jsx:836`).
  - The medicine search box is squeezed to about 100 px ("Search m").
  - The first grid row shows the literal text "Sr.No" (`BillingCounterView.jsx:542`).
  - The "TOTAL (INCL. GST)" and "MEDICINE NAME / SEARCH" headers wrap.
  - The Complete-sale bar starts below the fold at 900 px.
  - The "Live Status" pill means nothing.
  - On a phone: Cash overlaps Hold Bill, and UPI overlaps Clear Cart and Complete Sale.
- **Manufacturers**: two 20 × 20 icon buttons overlap inside the search box.
- **Returns**: "📜 Returns History Log" wraps.
- **Expiry**: tabs wrap on a phone.
- **Dashboard**: the "Open Inventory View →" link is 16 px tall.

### Clinic admin

- **Overview**
  - The patients mini-table is cut off on the right.
  - "Manage registered **hospital** patients" (`HospitalAdminDashboard.jsx:2948`).
  - Numbering starts at PAT7 / OPD-7 / DOC2 (1.8).

### Super Admin

- **Hospitals table**: the Actions column is cut off at 1440 px.
- **Sidebar**: repeats "Inventory Items / Patient Instructions / Plans / Tickets / FAQs" under each of Hospital, Clinic and Pharmacy.
- **ID column**: shows a cut hash ("…7a3b8712"); the full custom ID is 35 characters ("HSP9bffd…").
- **Subscription**: shows "Paid" for a facility with no recorded payment.
- **Single Doctor column**: shown for hospitals.
- **Small buttons**: "Edit plan" is 16 × 16 px; Medicines Edit/Delete are 20 px tall; on a phone, Medicines Previous/Next and Legal "New draft" wrap.

## Phase 5 — Phone layout and accessibility

- Every data table is unusable at 390 px: columns are cut off and the actions are out of reach. Use card rows below `md`.
- Buttons that wrap on a phone: Add Appointment, Add Patient, Export CSV, Print PDF, + Add Fee, Calendar Prev/Next, Schedule Prev/This week/Next, the IPD, OT and Expiry tabs, and Pharmacy Walk-In / Doctor Prescription / Hold / Held / Clear.
- Icon-only buttons with no label: row ⋮ menus on the Doctors, Pharmacists, Receptionists and Nurses lists.
- Inputs with no label: list search boxes, preset inputs and selects, the Help search.
- Tap targets under 24 px: "Show password", "Hide", "Raise a support ticket", "Edit plan", Medicines Edit/Delete, "View Requests →", "Open Inventory View →".
- Help drawer: add a backdrop and a focus trap; stop it covering the header.

## Phase 6 — Wording and naming

- **One verb per action:**
  - Add vs Create vs Schedule vs New.
  - OPD button names (see Receptionist).
  - "Print" vs "Print Case Paper".
- **Empty states that contradict the screen:**
  - IPD: "Admit Patient **(top right)**" while the button is on the left (`ReceptionistDashboard.jsx:2038`).
  - Patients: "…start scheduling appointments" (`HospitalAdminDashboard.jsx:3458`).
  - Billing: "Billing module is active…".
- **Hospital vs clinic wording:** "hospital patients", "in-clinic", "this hospital".
- **Jargon:** "Command Center", "Enterprise Tax & GST Summary", "FEFO Risk Profile", "Demand Leaderboard", "platform notes".

## Phase 7 — Product gaps (features, not bugs)

- OT → billing (1.6).
- Apply the advance to all of a stay's bills (1.4).
- Treat the OT ward as a theatre, not a bed (1.7).
- An Appointments history view.
- Billing export.
- Daily Collection split by advance, refund and insurance.
- Carried over from the 17–19 Nov walkthrough, re-verify:
  - OPD in-clinic items and the legacy IPD `/administer` path lower `Medicine.stockQuantity` but not the batches.
  - OT safety gates default OFF and were never tested switched on.
  - A single-doctor clinic defaults to HAS_RECEPTIONIST, so its doctor has no "New OPD" until the mode is set to BOTH.

## Phase 0 — Not yet covered (finish the audit before calling it complete)

The full, every-flow pass this audit set out to do still needs these flows walked:

- Pharmacy purchase → sale → return and refund money flow.
- OT request → schedule → start → complete, and the 15 NABH forms.
- ICU charting (vitals, infusions, ventilator, scores, alerts).
- Insurance claims.
- Appointment booking.
- Patient import.
- Visual check of every PDF.
- Plan limits and demo expiry.
- The legal acceptance gate with documents published.
- Live WebSocket refresh.
- Performance with realistic data volume.
- The real VPS configuration (time zone, nginx log format).

Screenshots from this run were saved to the session scratchpad, which is temporary:
`/private/tmp/claude-501/hmsa/crawl/out/<role>/` and `/private/tmp/claude-501/hmsa/crawl/flow/`.

---

# Solutions (design proposal, 2 Dec 2026)

**Tags:**

- ✅ Safe to build now: inside the normal scope rules.
- 🔒 Needs owner approval first. CLAUDE.md requires escalation before changing security, error handling, billing, tenancy/numbering or deployment.

## Phase 1 — correctness and money

| #         | Solution                                                                                                                                                                                                                                                                                                                                                                                 | Tag                          |
| --------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------- |
| 1.1       | Look up the OPD visit's own bill only: `findFirstByOpdIdAndBillingTypeOrderByIdDesc(opdId, "OPD")` in both print paths, and stop `findByOpdId` returning one row when two can exist. Regression test: admit from OPD, then print case paper and medicines → 200.                                                                                                                         | ✅                           |
| 1.2       | "Belongs to another hospital" → `ResourceNotFoundException` (404, does not reveal the record exists). A role or permission refusal → `AccessDeniedException` (403). A bad or deactivated "Performed By" nurse → `IllegalArgumentException` (400). Keep 401 only for a missing or expired login. An architecture test fails the build on new `UnauthorizedException(…another hospital…)`. | 🔒 security / error handling |
| 1.3       | The checkout modal lists **every** open bill (number, type, amount), then shows the net in one line: "Collect ₹600 for BIL1001 (OPD) · Return ₹4,000 advance → **Net: return ₹3,400 to the patient**". The submit button names the net action.                                                                                                                                           | ✅                           |
| 1.4       | Real fix: at checkout, apply the unused IPD advance to the patient's other open bills of the same stay, as a recorded transfer (`ADVANCE_APPLIED` lines). Only the remainder is refunded.                                                                                                                                                                                                | 🔒 billing                   |
| 1.5       | One money-balance formatter: negative balance → "Refund due ₹3,400" / "Advance ₹4,000 in hand"; a paid bill with credit shows "Paid · ₹4,000 credit". Used by Patient File and the bill lists.                                                                                                                                                                                           | ✅                           |
| 1.6       | OT charges: on surgery COMPLETE, add a theatre charge (theatre rate × hours, from an "OT charges" setting) and surgeon / anaesthetist fees as lines on the IPD bill. Each line carries the surgery number, so it is added only once.                                                                                                                                                     | 🔒 billing (new feature)     |
| 1.7       | A ward is a **theatre** when an OT room was made from it (`ot_rooms.source_ward_id`). Theatres are left out of inpatient bed counts (Overview, nurse dashboard, ICU/Beds boards, Reception → Beds), out of "UNSTAFFED" warnings and out of admit pickers. The OT setup card keeps offering to convert OT-named wards.                                                                    | ✅                           |
| 1.8 / 1.9 | Number **new** patients, OPD cases and staff per facility (`PAT1`, `OPD-1`, `DOC1`, `PHA1`, `OTI1` …), using a per-facility counter row locked like the IPD number. Existing numbers never change.                                                                                                                                                                                       | 🔒 tenancy / numbering       |
| 1.10      | Check the VPS time zone. If it is not Asia/Kolkata, set `-Duser.timezone=Asia/Kolkata` in the service unit, plus a startup check that logs a warning when the JVM zone differs. Existing data must be checked first (UTC wall-clock rows).                                                                                                                                               | 🔒 deployment (Kartik)       |
| 1.11      | The Fees screen shows the effective fee ("₹500 — default, not set yet") rather than an empty 0.00, with "Set" to override.                                                                                                                                                                                                                                                               | ✅                           |

## Phase 2 — data and API

| #          | Solution                                                                                                                                                                                                                              | Tag                                                |
| ---------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------- |
| 2.1        | Fix the migration table name to `medicine_purchase` (plus `schema-full.sql` check).                                                                                                                                                   | ✅                                                 |
| 2.2        | Move `unitPrice` columns to `DECIMAL(12,2)` / `BigDecimal`.                                                                                                                                                                           | 🔒 schema + pharmacy money (later, own checkpoint) |
| 2.3        | Return small response DTOs from nurse / OT in-charge / hospital create and from IPD admit (same field names the frontend already reads). Mark `User` internals `@JsonIgnore`.                                                         | ✅                                                 |
| 2.4        | One error body everywhere: `{success:false, code, error, message, requestId, errors?}`.                                                                                                                                               | 🔒 global error handling                           |
| 2.5 / 2.6  | `PUT /patients/{id}` accepts the public id too. Facility-type-aware wording ("this clinic").                                                                                                                                          | ✅                                                 |
| 2.7        | WebSocket auth by a short-lived one-time ticket (`POST /ws-ticket`), not the JWT in the URL.                                                                                                                                          | 🔒 security                                        |
| 2.8        | Replace every `window.prompt`/`confirm`/`alert` with the app's `ConfirmContext` / a small input dialog. The branch password uses a masked field with confirmation.                                                                    | ✅                                                 |
| 2.9 – 2.13 | Log inside the empty catches; fix the real hook-dependency bugs (midnight date roll, `tabs` memo); `type="button"` on pagination and page buttons; fix the stale comment; audit text shows names, not ids or `null`, and a dash once. | ✅                                                 |

## Phase 3 — design foundation (fixes most of Phase 4–6 at once)

- **Tokens:** one primary colour (the current brand `sky-700`); secondary = white outline; danger = red outline (solid red only inside the confirm dialog); success green only for "Collect / Complete".
- **Shared components:**
  - `Button` (variants primary / secondary / danger / ghost / link; sizes sm 32 px · md 40 px · lg 44 px).
  - `PageHeader` (title, subtitle, actions; toolbar controls all 40 px).
  - `SearchInput` (min-width so placeholders never cut).
  - `StatusBadge` (enum → readable label).
  - `formatDate` / `formatDateTime` (one Indian format: "2 Dec 2026, 10:02 pm").
  - `formatMoney` ("₹1,000" / "₹1,000.50").
  - An icon map for every sidebar item.
- **Migration:** screen by screen, most-used first:
  1. OPD lists (admin / doctor / reception)
  2. Patients
  3. IPD
  4. Billing
  5. Overview
  6. Pharmacy counter
  7. Nurse screens
  8. Settings and the rest
- **Phone:** tables turn into card rows below 768 px (in `DataTable`, once).

## Phases 4–6

Apply the components above to each screen listed in Phase 4, then fix the wording list in Phase 6. Done per screen group, each with screenshots before and after.

---

# Status (2 Dec 2026, branch `fix/audit-phase1`, local commits only)

**Done**

- `a6ee6afa`: 1.1–1.11, 2.1, 2.3, 2.5, 2.6, 2.8, 2.11. Verified against the running app:
  - OPD-1 prints after admission.
  - Discharge applied ₹600 of the advance to the OPD bill and refunded ₹3,400.
  - A new facility starts at PAT1 / DOC1; an existing one carries on after its highest number.
- `48b53445`: first UI checkpoint covering 3.1, 3.2, the table layout, 3.7, 3.8, the Phase 4 items for Overview / Patients / OPD lists / Settings / Wards / Billing / IPD case, and most of Phase 6.

**Done in the third checkpoint (3 Dec)**

- Pharmacy admin page in the app's light style.
- Calendar: full grid, moved under Patient Management.
- Help drawer: backdrop added; FAQ count and wording fixed.
- Pharmacy counter: real page titles, roomier medicine search, action bar always in view, no emoji icons.
- Daily Collection and Inventory headers.
- OT Board title.
- Nurse in-charge quick actions: one primary, the rest plain.
- Nurse status pills.
- Drawn notification bell.
- Shared date formatting replaces 15 ad-hoc formats (audit logs keep seconds on purpose).
- Phone cards for the reception OPD list.
- 2.9: empty catches now log. A consultation is no longer recorded under "the first active doctor" when several exist.
- 2.10: the nurse tabs effect no longer runs on every render.
- 2.13: the ward audit text shows nurse names.

**Done in the fourth checkpoint (3 Dec, approved by the owner that day)**

- 2.2 Unit prices are exact money: `DECIMAL(12,2)` / `BigDecimal` on 5 tables (V58), values kept.
  The two hospital-inventory tables, missing from `schema-full.sql`, are now recorded there.
- 2.4 One error body for every endpoint (`docs/HMS_ERROR_CONTRACT.md`):
  - Validation errors now carry `error`.
  - Empty 404/400 replies are gone.
  - A role refusal caught at a controller is 403, not 500.
  - A failed consultation no longer sends the raw exception text to the browser.
- 2.7 The live-update connection uses a one-time 30-second ticket; the login token is refused in
  the URL.
- 1.10 The Docker image runs in Asia/Kolkata. The VPS steps are in
  `docs/deployment/SINGLE_SERVER.md`.

**Still open**

- Kartik: check `timedatectl` on the VPS and follow `SINGLE_SERVER.md` → "Server time zone".
  Decide with the owner first if the server is on UTC (existing rows are in UTC wall-clock time).
