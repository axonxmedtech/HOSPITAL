package com.hms.service.hospital.privacy;

import com.hms.entity.Patient;
import com.hms.entity.PatientConsent;
import com.hms.entity.PatientPrivacyNotice;
import com.hms.exception.ResourceNotFoundException;
import com.hms.exception.UnauthorizedException;
import com.hms.repository.PatientConsentRepository;
import com.hms.repository.PatientRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.util.ClientIp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Patients' privacy consent (DPDP Act s.6): recorded at registration, later at the desk, or
 * withdrawn. Never blocks care: the desk may register with consent PENDING in an emergency (a
 * legitimate use, s.7), and the patient is flagged until consent is recorded.
 *
 * <p>History is append-only; the patient's state is the latest row, or NOT_RECORDED when there is
 * none (patients registered before this feature, or imported).
 */
@Service
public class PatientConsentService {

    public static final String NOT_RECORDED = "NOT_RECORDED";
    static final String GUARDIAN = "GUARDIAN";
    static final Set<String> GIVEN_BY = Set.of("PATIENT", GUARDIAN);
    static final Set<String> METHODS = Set.of("VERBAL", "SIGNED_PAPER");
    static final int ADULT_AGE = 18;

    private final PatientConsentRepository consents;
    private final PatientRepository patients;
    private final PatientNoticeService noticeService;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    public PatientConsentService(PatientConsentRepository consents, PatientRepository patients,
                                 PatientNoticeService noticeService, SecurityContextHelper securityHelper,
                                 AuditLogService auditLogService) {
        this.consents = consents;
        this.patients = patients;
        this.noticeService = noticeService;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    // ---------- validation ----------

    /**
     * Checks a registration choice before the patient is created, so a bad choice never leaves a
     * patient without a record. Returns the normalised choice.
     */
    public ConsentChoice validateForRegistration(ConsentChoice c, LocalDate dateOfBirth) {
        if (c == null || c.status() == null) {
            throw new IllegalArgumentException("Record the patient's privacy consent, or choose "
                    + "\"Emergency - take consent later\"");
        }
        String status = c.status().trim().toUpperCase();
        if (PatientConsent.PENDING.equals(status)) {
            return new ConsentChoice(status, null, null, null, null, language(c.language()),
                    note(c.note(), "EMERGENCY"));
        }
        if (!PatientConsent.GIVEN.equals(status)) throw new IllegalArgumentException("Unknown consent choice");
        return validateGiven(c, dateOfBirth);
    }

    private ConsentChoice validateGiven(ConsentChoice c, LocalDate dateOfBirth) {
        String givenBy = c.givenBy() == null ? "" : c.givenBy().trim().toUpperCase();
        if (!GIVEN_BY.contains(givenBy)) throw new IllegalArgumentException("Choose who gave consent: patient or guardian");
        if (isMinor(dateOfBirth) && !GUARDIAN.equals(givenBy)) {
            throw new IllegalArgumentException("The patient is under 18: consent must be given by a parent or guardian");
        }
        String gName = null;
        String gRelation = null;
        if (GUARDIAN.equals(givenBy)) {
            gName = bounded(c.guardianName(), 2, 120, "the guardian's name");
            gRelation = bounded(c.guardianRelation(), 2, 60, "the guardian's relationship to the patient");
        }
        String method = c.method() == null || c.method().isBlank() ? "VERBAL" : c.method().trim().toUpperCase();
        if (!METHODS.contains(method)) throw new IllegalArgumentException("Unknown consent method");
        return new ConsentChoice(PatientConsent.GIVEN, givenBy, gName, gRelation, method, language(c.language()),
                note(c.note(), null));
    }

    static boolean isMinor(LocalDate dob) {
        return dob != null && Period.between(dob, LocalDate.now(ZoneId.systemDefault())).getYears() < ADULT_AGE;
    }

    // ---------- recording ----------

    /** Records a choice already checked by {@link #validateForRegistration}, for a just-created patient. */
    @Transactional
    public PatientConsent recordAtRegistration(Patient patient, ConsentChoice validated) {
        return save(patient, validated);
    }

    /** A patient created by an appointment booking: consent is taken when they arrive. */
    @Transactional
    public PatientConsent recordPendingForBooking(Patient patient) {
        return save(patient, new ConsentChoice(PatientConsent.PENDING, null, null, null, null, "EN", "APPOINTMENT"));
    }

    /** Consent given later at the desk (after an emergency registration, or an old patient). */
    @Transactional
    public Map<String, Object> recordConsent(String patientPublicId, ConsentChoice c) {
        Patient p = patient(patientPublicId);
        if (c == null) throw new IllegalArgumentException("No consent details");
        save(p, validateGiven(c, p.getDateOfBirth()));
        return view(patientPublicId);
    }

    @Transactional
    public Map<String, Object> withdraw(String patientPublicId, String reason) {
        Patient p = patient(patientPublicId);
        PatientConsent latest = consents.findFirstByHospitalIdAndPatientIdOrderByIdDesc(p.getHospitalId(), p.getId())
                .orElse(null);
        if (latest == null || !PatientConsent.GIVEN.equals(latest.getStatus())) {
            throw new IllegalArgumentException("There is no consent on record to withdraw");
        }
        String why = bounded(reason, 3, 500, "the reason for withdrawal");
        PatientConsent w = base(p);
        w.setStatus(PatientConsent.WITHDRAWN);
        w.setNoticeId(latest.getNoticeId());
        w.setNoticeVersion(latest.getNoticeVersion());
        w.setContentHash(latest.getContentHash());
        w.setNote(why);
        consents.save(w);
        audit("PATIENT_CONSENT_WITHDRAWN", "Reason: " + why, p, w);
        return view(patientPublicId);
    }

    private PatientConsent save(Patient p, ConsentChoice c) {
        PatientConsent row = base(p);
        row.setStatus(c.status());
        row.setGivenBy(c.givenBy());
        row.setGuardianName(c.guardianName());
        row.setGuardianRelation(c.guardianRelation());
        row.setMethod(c.method());
        row.setLanguage(c.language());
        row.setNote(c.note());
        if (PatientConsent.GIVEN.equals(c.status())) {
            PatientPrivacyNotice n = noticeService.currentFor(p.getHospitalId());
            row.setNoticeId(n.getId());
            row.setNoticeVersion(n.getVersion());
            row.setContentHash(n.getContentHash());
        }
        PatientConsent saved = consents.save(row);
        boolean given = PatientConsent.GIVEN.equals(c.status());
        audit(given ? "PATIENT_CONSENT_GIVEN" : "PATIENT_CONSENT_PENDING",
                given ? givenDetail(c, saved) : "Pending: " + c.note(), p, saved);
        return saved;
    }

    /** "Notice v2 (EN), by GUARDIAN Asha (Mother), VERBAL" for the audit trail. */
    private static String givenDetail(ConsentChoice c, PatientConsent saved) {
        String guardian = c.guardianName() == null ? "" : " " + c.guardianName() + " (" + c.guardianRelation() + ")";
        return "Notice v" + saved.getNoticeVersion() + " (" + c.language() + "), by " + c.givenBy() + guardian
                + ", " + c.method();
    }

    private PatientConsent base(Patient p) {
        PatientConsent row = new PatientConsent();
        row.setHospitalId(p.getHospitalId());
        row.setPatientId(p.getId());
        row.setRecordedBy(currentEmail());
        row.setRecordedByRole(currentRole());
        row.setIpAddress(ClientIp.current());
        row.setRecordedAt(LocalDateTime.now(ZoneId.systemDefault()));
        return row;
    }

    // ---------- reading ----------

    /** The patient's consent state, whether it predates the current notice, and the full history. */
    @Transactional
    public Map<String, Object> view(String patientPublicId) {
        Patient p = patient(patientPublicId);
        List<PatientConsent> history = consents.findByHospitalIdAndPatientIdOrderByIdDesc(p.getHospitalId(), p.getId());
        PatientPrivacyNotice current = noticeService.currentFor(p.getHospitalId());
        Map<String, Object> out = new LinkedHashMap<>();
        PatientConsent latest = history.isEmpty() ? null : history.get(0);
        out.put("status", latest == null ? NOT_RECORDED : latest.getStatus());
        out.put("minor", isMinor(p.getDateOfBirth()));
        out.put("currentNoticeVersion", current.getVersion());
        out.put("noticeUpdatedSinceConsent", latest != null && PatientConsent.GIVEN.equals(latest.getStatus())
                && latest.getNoticeVersion() != null && latest.getNoticeVersion() < current.getVersion());
        out.put("needsAttention", latest == null || !PatientConsent.GIVEN.equals(latest.getStatus()));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PatientConsent c : history) rows.add(row(c));
        out.put("history", rows);
        return out;
    }

    /** Latest status per patient id (NOT_RECORDED when none), for list badges. Caller's hospital only. */
    public Map<Long, String> statuses(Collection<Long> patientIds) {
        Long hospitalId = requireHospitalId();
        Map<Long, String> out = new HashMap<>();
        if (patientIds == null || patientIds.isEmpty()) return out;
        for (Long id : patientIds) out.put(id, NOT_RECORDED);
        for (PatientConsent c : consents.latestFor(hospitalId, patientIds)) out.put(c.getPatientId(), c.getStatus());
        return out;
    }

    static Map<String, Object> row(PatientConsent c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", c.getStatus());
        m.put("givenBy", c.getGivenBy());
        m.put("guardianName", c.getGuardianName());
        m.put("guardianRelation", c.getGuardianRelation());
        m.put("method", c.getMethod());
        m.put("language", c.getLanguage());
        m.put("noticeVersion", c.getNoticeVersion());
        m.put("note", c.getNote());
        m.put("recordedBy", c.getRecordedBy());
        m.put("recordedByRole", c.getRecordedByRole());
        m.put("recordedAt", c.getRecordedAt());
        return m;
    }

    /** The patient (caller's hospital only) — also used by the PDF. */
    public Patient patient(String publicId) {
        Long hospitalId = requireHospitalId();
        var byPublicId = patients.findByPublicIdAndHospitalId(publicId, hospitalId);
        if (byPublicId.isPresent()) return byPublicId.get();
        // Screens that hold only the numeric id (OPD / admission forms) may pass it instead.
        if (publicId != null && publicId.matches("\\d{1,18}")) {
            return patients.findByIdAndHospitalId(Long.valueOf(publicId), hospitalId)
                    .orElseThrow(() -> new ResourceNotFoundException("Patient not found"));
        }
        throw new ResourceNotFoundException("Patient not found");
    }

    // ---------- helpers ----------

    private static String language(String l) {
        String v = l == null ? "EN" : l.trim().toUpperCase();
        return PatientNoticeService.LANGUAGES.contains(v) ? v : "EN";
    }

    private static String note(String n, String fallback) {
        if (n == null || n.isBlank()) return fallback;
        String t = n.trim();
        return t.length() > 500 ? t.substring(0, 500) : t;
    }

    private static String bounded(String v, int min, int max, String what) {
        String t = v == null ? "" : v.trim();
        if (t.length() < min || t.length() > max) {
            throw new IllegalArgumentException("Please enter " + what + " (" + min + "-" + max + " characters)");
        }
        return t;
    }

    private Long requireHospitalId() {
        Long h = securityHelper.getCurrentHospitalId();
        if (h == null) throw new UnauthorizedException("Hospital ID not found");
        return h;
    }

    private String currentEmail() {
        try { return securityHelper.getCurrentUserEmail(); } catch (RuntimeException e) { return null; }
    }

    private String currentRole() {
        try { return securityHelper.getCurrentUserRole(); } catch (RuntimeException e) { return null; }
    }

    private void audit(String action, String details, Patient p, PatientConsent c) {
        try {
            auditLogService.logAction(action, "Patient " + p.getPublicId() + ": " + details, currentEmail(),
                    p.getHospitalId(), "PATIENT_CONSENT", String.valueOf(c.getId()), null);
        } catch (Exception e) { /* best-effort */ }
    }
}
