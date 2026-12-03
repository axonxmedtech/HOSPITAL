package com.hms.service.hospital.privacy;

import com.hms.entity.Hospital;
import com.hms.entity.HospitalPrivacySettings;
import com.hms.entity.PatientPrivacyNotice;
import com.hms.exception.UnauthorizedException;
import com.hms.repository.HospitalPrivacySettingsRepository;
import com.hms.repository.HospitalRepository;
import com.hms.repository.PatientPrivacyNoticeRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A facility's patient privacy notice (versioned, EN / HI / MR) and its grievance officer.
 *
 * <p>A facility that has never set one up gets version 1 published automatically from
 * {@link PatientNoticeTemplate}, filled with its name, address and grievance officer, so the front
 * desk can record consent from day one. The admin edits a draft and publishes it to change the text;
 * published text is frozen (content_hash) and consents point at the version they were given under.
 */
@Service
public class PatientNoticeService {

    private static final String HOSPITAL_NOT_FOUND = "Hospital not found";
    /** Who an automatic action is recorded as when no one is signed in. */
    private static final String SYSTEM = "system";

    /**
     * name@domain.tld: one '@', no spaces, a dot inside the domain. Plain code rather than a regex,
     * so no input can make the check backtrack or recurse (Sonar S5998 / S8786).
     */
    static boolean looksLikeEmail(String e) {
        if (e.isEmpty() || e.chars().anyMatch(Character::isWhitespace)) return false;
        int at = e.indexOf('@');
        if (at <= 0 || at != e.lastIndexOf('@')) return false;
        String domain = e.substring(at + 1);
        int dot = domain.indexOf('.');
        return dot > 0 && !domain.endsWith(".") && !domain.contains("..");
    }

    public static final List<String> LANGUAGES = List.of("EN", "HI", "MR");
    static final int MAX_CONTENT = 50_000;

    private final PatientPrivacyNoticeRepository notices;
    private final HospitalPrivacySettingsRepository settingsRepository;
    private final HospitalRepository hospitals;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    public PatientNoticeService(PatientPrivacyNoticeRepository notices,
                                HospitalPrivacySettingsRepository settingsRepository,
                                HospitalRepository hospitals, SecurityContextHelper securityHelper,
                                AuditLogService auditLogService) {
        this.notices = notices;
        this.settingsRepository = settingsRepository;
        this.hospitals = hospitals;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    // ---------- current notice ----------

    /** The caller's facility's published notice, publishing version 1 from the template if none exists. */
    @Transactional
    public PatientPrivacyNotice current() {
        return currentFor(requireHospitalId());
    }

    @Transactional
    public PatientPrivacyNotice currentFor(Long hospitalId) {
        return notices.findFirstByHospitalIdAndStatus(hospitalId, PatientPrivacyNotice.PUBLISHED)
                .orElseGet(() -> seed(hospitalId));
    }

    /**
     * First notice for a facility. The hospital row lock serialises two desks registering the
     * facility's first patients at the same moment, so only one version 1 is created.
     */
    private PatientPrivacyNotice seed(Long hospitalId) {
        Hospital h = hospitals.lockById(hospitalId)
                .orElseThrow(() -> new UnauthorizedException(HOSPITAL_NOT_FOUND));
        var existing = notices.findFirstByHospitalIdAndStatus(hospitalId, PatientPrivacyNotice.PUBLISHED);
        if (existing.isPresent()) return existing.get();
        PatientPrivacyNotice n = fromTemplate(h, hospitalId);
        n.setVersion(notices.maxVersion(hospitalId) + 1);
        n.setChangeSummary("Standard notice, published automatically");
        publishInto(n, SYSTEM);
        PatientPrivacyNotice saved = notices.save(n);
        audit("PATIENT_NOTICE_PUBLISHED", "v" + saved.getVersion() + " (standard text) sha256=" + saved.getContentHash(),
                hospitalId, saved.getId(), SYSTEM);
        return saved;
    }

    private PatientPrivacyNotice fromTemplate(Hospital h, Long hospitalId) {
        String contact = grievanceContact(settingsRepository.findByHospitalId(hospitalId).orElse(null));
        PatientPrivacyNotice n = new PatientPrivacyNotice();
        n.setHospitalId(hospitalId);
        n.setContentEn(PatientNoticeTemplate.fill("EN", h.getName(), h.getAddress(), contact));
        n.setContentHi(PatientNoticeTemplate.fill("HI", h.getName(), h.getAddress(), contact));
        n.setContentMr(PatientNoticeTemplate.fill("MR", h.getName(), h.getAddress(), contact));
        n.setCreatedBy(currentEmailOr(SYSTEM));
        n.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        return n;
    }

    // ---------- admin: versions ----------

    public List<PatientPrivacyNotice> versions() {
        return notices.findByHospitalIdOrderByVersionDesc(requireHospitalId());
    }

    /**
     * Opens a draft: the existing one if there is one, otherwise a copy of the current notice (or,
     * with {@code fromTemplate}, the standard text refilled with today's facility details).
     */
    @Transactional
    public PatientPrivacyNotice openDraft(boolean fromTemplate) {
        Long hospitalId = requireHospitalId();
        for (PatientPrivacyNotice n : notices.findByHospitalIdOrderByVersionDesc(hospitalId)) {
            if (PatientPrivacyNotice.DRAFT.equals(n.getStatus())) {
                if (fromTemplate) {
                    Hospital h = hospitals.lockById(hospitalId)
                            .orElseThrow(() -> new UnauthorizedException(HOSPITAL_NOT_FOUND));
                    PatientPrivacyNotice t = fromTemplate(h, hospitalId);
                    n.setContentEn(t.getContentEn());
                    n.setContentHi(t.getContentHi());
                    n.setContentMr(t.getContentMr());
                    return notices.save(n);
                }
                return n;
            }
        }
        PatientPrivacyNotice base = currentFor(hospitalId);
        PatientPrivacyNotice d;
        if (fromTemplate) {
            Hospital h = hospitals.lockById(hospitalId)
                    .orElseThrow(() -> new UnauthorizedException(HOSPITAL_NOT_FOUND));
            d = fromTemplate(h, hospitalId);
        } else {
            d = new PatientPrivacyNotice();
            d.setHospitalId(hospitalId);
            d.setContentEn(base.getContentEn());
            d.setContentHi(base.getContentHi());
            d.setContentMr(base.getContentMr());
            d.setCreatedBy(currentEmailOr(SYSTEM));
            d.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        }
        d.setStatus(PatientPrivacyNotice.DRAFT);
        d.setVersion(notices.maxVersion(hospitalId) + 1);
        return notices.save(d);
    }

    @Transactional
    public PatientPrivacyNotice updateDraft(Long id, String en, String hi, String mr, String changeSummary) {
        PatientPrivacyNotice d = draft(id);
        if (en != null) d.setContentEn(checked(en, "English", true));
        if (hi != null) d.setContentHi(checked(hi, "Hindi", false));
        if (mr != null) d.setContentMr(checked(mr, "Marathi", false));
        if (changeSummary != null) {
            String s = changeSummary.trim();
            d.setChangeSummary(s.isEmpty() ? null : s.substring(0, Math.min(500, s.length())));
        }
        return notices.save(d);
    }

    /** Publishes a draft: freezes its text and retires the previous version. */
    @Transactional
    public PatientPrivacyNotice publish(Long id) {
        PatientPrivacyNotice d = draft(id);
        notices.findFirstByHospitalIdAndStatus(d.getHospitalId(), PatientPrivacyNotice.PUBLISHED).ifPresent(old -> {
            old.setStatus(PatientPrivacyNotice.RETIRED);
            notices.save(old);
        });
        publishInto(d, currentEmailOr(SYSTEM));
        PatientPrivacyNotice saved = notices.save(d);
        audit("PATIENT_NOTICE_PUBLISHED", "v" + saved.getVersion() + " sha256=" + saved.getContentHash(),
                d.getHospitalId(), saved.getId(), securityHelper.getCurrentUserEmail());
        return saved;
    }

    private static void publishInto(PatientPrivacyNotice n, String by) {
        n.setContentHash(hash(n));
        n.setStatus(PatientPrivacyNotice.PUBLISHED);
        n.setPublishedBy(by);
        n.setPublishedAt(LocalDateTime.now(ZoneId.systemDefault()));
    }

    /** The notice text in one language, falling back to English when that language is empty. */
    public static String text(PatientPrivacyNotice n, String language) {
        String t = switch (language == null ? "EN" : language) {
            case "HI" -> n.getContentHi();
            case "MR" -> n.getContentMr();
            default -> n.getContentEn();
        };
        return t == null || t.isBlank() ? n.getContentEn() : t;
    }

    // ---------- grievance officer ----------

    public Map<String, Object> settings() {
        HospitalPrivacySettings s = settingsRepository.findByHospitalId(requireHospitalId()).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("grievanceOfficerName", s == null ? null : s.getGrievanceOfficerName());
        m.put("grievanceOfficerEmail", s == null ? null : s.getGrievanceOfficerEmail());
        m.put("grievanceOfficerPhone", s == null ? null : s.getGrievanceOfficerPhone());
        return m;
    }

    @Transactional
    public Map<String, Object> updateSettings(String name, String email, String phone) {
        Long hospitalId = requireHospitalId();
        String n = trimToNull(name, 120, "Name");
        String e = trimToNull(email, 255, "Email");
        String p = trimToNull(phone, 30, "Phone");
        if (e != null && !looksLikeEmail(e)) throw new IllegalArgumentException("Please enter a valid email");
        if (n == null || (e == null && p == null)) {
            throw new IllegalArgumentException("Enter the grievance officer's name and an email or phone number");
        }
        HospitalPrivacySettings s = settingsRepository.findByHospitalId(hospitalId).orElseGet(() -> {
            HospitalPrivacySettings x = new HospitalPrivacySettings();
            x.setHospitalId(hospitalId);
            return x;
        });
        s.setGrievanceOfficerName(n);
        s.setGrievanceOfficerEmail(e);
        s.setGrievanceOfficerPhone(p);
        s.setUpdatedBy(securityHelper.getCurrentUserEmail());
        s.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        settingsRepository.save(s);
        audit("PRIVACY_GRIEVANCE_OFFICER_UPDATED", n + " / " + (e == null ? "" : e) + " / " + (p == null ? "" : p),
                hospitalId, s.getId(), securityHelper.getCurrentUserEmail());
        return settings();
    }

    static String grievanceContact(HospitalPrivacySettings s) {
        if (s == null || s.getGrievanceOfficerName() == null) return null;
        StringBuilder b = new StringBuilder(s.getGrievanceOfficerName());
        if (s.getGrievanceOfficerPhone() != null) b.append(", ").append(s.getGrievanceOfficerPhone());
        if (s.getGrievanceOfficerEmail() != null) b.append(", ").append(s.getGrievanceOfficerEmail());
        return b.toString();
    }

    // ---------- helpers ----------

    private PatientPrivacyNotice draft(Long id) {
        return notices.findByIdAndHospitalIdAndStatus(id, requireHospitalId(), PatientPrivacyNotice.DRAFT)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Only a draft can be changed. A published notice is frozen: open a new draft."));
    }

    private static String checked(String text, String language, boolean required) {
        if (text.isBlank()) {
            if (required) throw new IllegalArgumentException("The " + language + " notice is empty");
            return null;
        }
        if (text.length() > MAX_CONTENT) {
            throw new IllegalArgumentException("The " + language + " notice is too long (max " + MAX_CONTENT + " characters)");
        }
        return text;
    }

    private static String trimToNull(String v, int max, String what) {
        if (v == null) return null;
        String t = v.trim();
        if (t.isEmpty()) return null;
        if (t.length() > max) throw new IllegalArgumentException(what + " is too long (max " + max + ")");
        return t;
    }

    static String hash(PatientPrivacyNotice n) {
        String all = "EN\n" + nz(n.getContentEn()) + "\nHI\n" + nz(n.getContentHi()) + "\nMR\n" + nz(n.getContentMr());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(all.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private Long requireHospitalId() {
        Long h = securityHelper.getCurrentHospitalId();
        if (h == null) throw new UnauthorizedException("Hospital ID not found");
        return h;
    }

    private String currentEmailOr(String fallback) {
        try {
            String e = securityHelper.getCurrentUserEmail();
            return e == null ? fallback : e;
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private void audit(String action, String details, Long hospitalId, Long id, String by) {
        try {
            auditLogService.logAction(action, details, by, hospitalId, "PATIENT_PRIVACY_NOTICE", String.valueOf(id), null);
        } catch (Exception e) { /* best-effort */ }
    }
}
