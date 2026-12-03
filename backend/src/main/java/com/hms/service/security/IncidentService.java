package com.hms.service.security;

import com.hms.entity.Hospital;
import com.hms.entity.IncidentFacilityNotice;
import com.hms.entity.SecurityIncident;
import com.hms.entity.SecurityIncidentEvent;
import com.hms.entity.User;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.HospitalRepository;
import com.hms.repository.IncidentFacilityNoticeRepository;
import com.hms.repository.SecurityIncidentEventRepository;
import com.hms.repository.SecurityIncidentRepository;
import com.hms.repository.UserRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.service.hospital.NotificationService;
import com.hms.util.Pages;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The security incident / breach register (DPDP Phase 4).
 *
 * <p>Every method takes the owner: {@code null} for an AxonX (platform) incident, worked by the
 * Super Admin, or the caller's hospital id for the facility's own incident. An incident is only
 * ever loaded scoped to its owner, so a facility never sees another's (or the platform's)
 * incidents — it sees only the notices sent to it.
 *
 * <p>Legal clocks, from detected_at: CERT-In 6 h (platform, cyber incident), each affected facility
 * 24 h (platform, personal data — our DPA), Data Protection Board 72 h and affected people without
 * delay (facility, personal data — DPDP Rules r.7).
 */
@Service
public class IncidentService {

    private static final String STATE = "state";
    private static final String SECURITY_INCIDENT = "SECURITY_INCIDENT";

    static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    static final List<String> FLOW = List.of(SecurityIncident.OPEN, SecurityIncident.CONTAINED,
            SecurityIncident.RESOLVED, SecurityIncident.CLOSED);
    static final Set<String> ACTIVE = Set.of(SecurityIncident.OPEN, SecurityIncident.CONTAINED, SecurityIncident.RESOLVED);
    static final Set<String> ALL = Set.copyOf(FLOW);
    static final Duration CERT_IN = Duration.ofHours(6);
    static final Duration FACILITY = Duration.ofHours(24);
    static final Duration BOARD = Duration.ofHours(72);

    private final SecurityIncidentRepository incidents;
    private final SecurityIncidentEventRepository events;
    private final IncidentFacilityNoticeRepository notices;
    private final HospitalRepository hospitals;
    private final UserRepository users;
    private final NotificationService notificationService;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    public IncidentService(SecurityIncidentRepository incidents, SecurityIncidentEventRepository events,
                           IncidentFacilityNoticeRepository notices, HospitalRepository hospitals,
                           UserRepository users, NotificationService notificationService,
                           SecurityContextHelper securityHelper, AuditLogService auditLogService) {
        this.incidents = incidents;
        this.events = events;
        this.notices = notices;
        this.hospitals = hospitals;
        this.users = users;
        this.notificationService = notificationService;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    public record IncidentInput(String title, String description, String severity, LocalDateTime detectedAt,
                                Boolean personalDataAffected, String dataCategories, Integer affectedCount,
                                Boolean certInRequired) {
    }

    public record IncidentUpdate(String status, String severity, Boolean personalDataAffected,
                                 String dataCategories, Integer affectedCount, Boolean certInRequired,
                                 String rootCause, String remediation) {
    }

    // ---------- create / read ----------

    @Transactional
    public Map<String, Object> create(Long owner, IncidentInput in) {
        if (in == null) throw new IllegalArgumentException("No incident details");
        SecurityIncident i = new SecurityIncident();
        i.setHospitalId(owner);
        i.setTitle(required(in.title(), 3, 200, "a short title"));
        i.setDescription(required(in.description(), 3, 4000, "what happened"));
        i.setSeverity(severity(in.severity()));
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        LocalDateTime detected = in.detectedAt() == null ? now : in.detectedAt();
        if (detected.isAfter(now.plusMinutes(5))) throw new IllegalArgumentException("The detection time is in the future");
        i.setDetectedAt(detected);
        i.setPersonalDataAffected(Boolean.TRUE.equals(in.personalDataAffected()));
        i.setDataCategories(optional(in.dataCategories(), 500));
        i.setAffectedCount(count(in.affectedCount()));
        i.setCertInRequired(owner == null && Boolean.TRUE.equals(in.certInRequired()));
        i.setStatus(SecurityIncident.OPEN);
        i.setCreatedBy(email());
        i.setCreatedAt(now);
        SecurityIncident saved = incidents.save(i);
        event(saved, "REPORTED", "Incident recorded (" + saved.getSeverity() + "), detected " + detected);
        audit(saved, "SECURITY_INCIDENT_RECORDED", saved.getTitle());
        return view(saved, true);
    }

    private static Set<String> statusesFor(String view) {
        if ("ALL".equalsIgnoreCase(view)) return ALL;
        if ("CLOSED".equalsIgnoreCase(view)) return Set.of(SecurityIncident.CLOSED);
        return ACTIVE;
    }

    public Map<String, Object> list(Long owner, String view, int page, int size) {
        Set<String> statuses = statusesFor(view);
        PageRequest pr = PageRequest.of(Math.max(0, page), Pages.cap(size));
        Page<SecurityIncident> p = owner == null ? incidents.platformIncidents(statuses, pr)
                : incidents.facilityIncidents(owner, statuses, pr);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SecurityIncident i : p.getContent()) rows.add(view(i, false));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows);
        out.put("totalElements", p.getTotalElements());
        out.put("totalPages", p.getTotalPages());
        out.put("page", p.getNumber());
        return out;
    }

    public Map<String, Object> detail(Long owner, Long id) {
        return view(load(owner, id), true);
    }

    // ---------- work it ----------

    /** Status moves forward only (OPEN → CONTAINED → RESOLVED → CLOSED); closing needs cause + fix. */
    @Transactional
    public Map<String, Object> update(Long owner, Long id, IncidentUpdate u) {
        SecurityIncident i = load(owner, id);
        if (SecurityIncident.CLOSED.equals(i.getStatus())) throw new IllegalArgumentException("This incident is closed");
        if (u == null) throw new IllegalArgumentException("Nothing to update");
        List<String> changes = new ArrayList<>();
        applyFacts(i, u, owner, changes);
        applyFindings(i, u, changes);
        applyStatus(i, u.status(), changes);
        if (changes.isEmpty()) return view(i, true);
        SecurityIncident saved = incidents.save(i);
        event(saved, "UPDATED", String.join("; ", changes));
        audit(saved, "SECURITY_INCIDENT_UPDATED", String.join("; ", changes));
        return view(saved, true);
    }

    /** Severity, personal data, CERT-In flag, data categories and count. */
    private void applyFacts(SecurityIncident i, IncidentUpdate u, Long owner, List<String> changes) {
        if (u.severity() != null && !u.severity().equalsIgnoreCase(i.getSeverity())) {
            changes.add("severity " + i.getSeverity() + " → " + severity(u.severity()));
            i.setSeverity(severity(u.severity()));
        }
        if (u.personalDataAffected() != null && !u.personalDataAffected().equals(i.getPersonalDataAffected())) {
            i.setPersonalDataAffected(u.personalDataAffected());
            changes.add("personal data affected: " + yesNo(u.personalDataAffected()));
        }
        if (u.certInRequired() != null && owner == null && !u.certInRequired().equals(i.getCertInRequired())) {
            i.setCertInRequired(u.certInRequired());
            changes.add("CERT-In reportable: " + yesNo(u.certInRequired()));
        }
        if (u.dataCategories() != null) {
            i.setDataCategories(optional(u.dataCategories(), 500));
            changes.add("data: " + i.getDataCategories());
        }
        if (u.affectedCount() != null) {
            i.setAffectedCount(count(u.affectedCount()));
            changes.add("people affected: " + i.getAffectedCount());
        }
    }

    /** Root cause and remediation. */
    private void applyFindings(SecurityIncident i, IncidentUpdate u, List<String> changes) {
        if (u.rootCause() != null) {
            i.setRootCause(optional(u.rootCause(), 4000));
            changes.add("root cause recorded");
        }
        if (u.remediation() != null) {
            i.setRemediation(optional(u.remediation(), 4000));
            changes.add("remediation recorded");
        }
    }

    /** Status moves forward only; closing needs the root cause and the remediation. */
    private void applyStatus(SecurityIncident i, String requested, List<String> changes) {
        if (requested == null || requested.equalsIgnoreCase(i.getStatus())) return;
        String to = requested.trim().toUpperCase();
        int from = FLOW.indexOf(i.getStatus());
        int target = FLOW.indexOf(to);
        if (target < 0) throw new IllegalArgumentException("Unknown status");
        if (target < from) throw new IllegalArgumentException("An incident's status only moves forward");
        if (SecurityIncident.CLOSED.equals(to)) {
            if (isBlank(i.getRootCause()) || isBlank(i.getRemediation())) {
                throw new IllegalArgumentException("Record the root cause and what was done before closing");
            }
            i.setClosedBy(email());
            i.setClosedAt(LocalDateTime.now(ZoneId.systemDefault()));
        }
        changes.add("status " + i.getStatus() + " → " + to);
        i.setStatus(to);
    }

    /** When a report was sent: now by default, never in the future nor before detection. */
    private static LocalDateTime reportTime(LocalDateTime at, LocalDateTime detectedAt) {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        LocalDateTime when = at == null ? now : at;
        if (when.isAfter(now.plusMinutes(5))) throw new IllegalArgumentException("The report time is in the future");
        if (when.isBefore(detectedAt)) throw new IllegalArgumentException("The report time is before the incident was detected");
        return when;
    }

    private static String yesNo(boolean b) {
        return b ? "yes" : "no";
    }

    /** A reference cut to the column's 120 characters (null stays null). */
    private static String ref120(String ref) {
        if (ref == null || ref.length() <= 120) return ref;
        return ref.substring(0, 120);
    }

    /**
     * Records that a report was made: CERT_IN (platform), BOARD or PRINCIPALS (facility). The time
     * is when it was actually sent (defaults to now), so a late report shows as late.
     */
    @Transactional
    public Map<String, Object> recordReport(Long owner, Long id, String kind, LocalDateTime at, String reference) {
        SecurityIncident i = load(owner, id);
        LocalDateTime when = reportTime(at, i.getDetectedAt());
        String ref = optional(reference, 1000);
        String k = kind == null ? "" : kind.trim().toUpperCase();
        switch (k) {
            case "CERT_IN" -> {
                if (owner != null) throw new IllegalArgumentException("CERT-In reports are filed by AxonX");
                i.setCertInReportedAt(when);
                i.setCertInReference(ref120(ref));
            }
            case "BOARD" -> {
                i.setBoardReportedAt(when);
                i.setBoardReference(ref120(ref));
            }
            case "PRINCIPALS" -> {
                i.setPrincipalsNotifiedAt(when);
                i.setPrincipalsNote(ref);
            }
            default -> throw new IllegalArgumentException("Unknown report");
        }
        SecurityIncident saved = incidents.save(i);
        event(saved, "REPORTED_" + k, "Reported at " + when + (ref == null ? "" : " — " + ref));
        audit(saved, "SECURITY_INCIDENT_REPORTED_" + k, ref == null ? "" : ref);
        return view(saved, true);
    }

    @Transactional
    public Map<String, Object> addNote(Long owner, Long id, String note) {
        SecurityIncident i = load(owner, id);
        event(i, "NOTE", required(note, 2, 4000, "the note"));
        return view(i, true);
    }

    /**
     * For the Super Admin's banner: AxonX incidents with a legal clock running (PENDING) or missed
     * (OVERDUE). Super Admins get no in-app notifications, so this is how a missed CERT-In or
     * facility-notice deadline stays in front of them.
     */
    public Map<String, Object> platformAttention() {
        int overdue = 0;
        int pending = 0;
        for (SecurityIncident i : incidents.activePlatformIncidents()) {
            for (Map<String, Object> d : deadlines(i)) {
                if ("OVERDUE".equals(d.get(STATE))) overdue++;
                else if ("PENDING".equals(d.get(STATE))) pending++;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("overdueDeadlines", overdue);
        out.put("pendingDeadlines", pending);
        return out;
    }

    // ---------- platform → facility notices ----------

    /** Tells each listed facility about a platform incident (once per facility) and alerts its admins. */
    @Transactional
    public Map<String, Object> notifyFacilities(Long id, List<String> hospitalPublicIds, String message) {
        SecurityIncident i = load(null, id);
        String msg = required(message, 10, 4000, "the message to the facilities");
        if (hospitalPublicIds == null || hospitalPublicIds.isEmpty()) throw new IllegalArgumentException("Choose the affected facilities");
        int sent = 0;
        List<String> names = new ArrayList<>();
        for (String pid : new java.util.LinkedHashSet<>(hospitalPublicIds)) {
            Hospital h = hospitals.findByPublicId(pid).orElseThrow(() -> new ResourceNotFoundException("Facility not found: " + pid));
            if (notices.findByIncidentIdAndHospitalId(i.getId(), h.getId()).isPresent()) continue;
            IncidentFacilityNotice n = new IncidentFacilityNotice();
            n.setIncidentId(i.getId());
            n.setHospitalId(h.getId());
            n.setMessage(msg);
            n.setNotifiedBy(email());
            n.setNotifiedAt(LocalDateTime.now(ZoneId.systemDefault()));
            notices.save(n);
            for (User admin : users.findByHospitalIdAndRoleAndIsActiveTrue(h.getId(), "HOSPITAL_ADMIN")) {
                notificationService.create(admin.getId(), h.getId(), SECURITY_INCIDENT,
                        "Security notice from AxonX", abbreviate(i.getTitle() + ": " + msg, 480),
                        "SECURITY_INCIDENT_NOTICE", n.getId());
            }
            try {
                auditLogService.logAction("SECURITY_INCIDENT_NOTICE_RECEIVED", i.getTitle(), email(), h.getId(),
                        SECURITY_INCIDENT, String.valueOf(i.getId()), null);
            } catch (Exception e) { /* best-effort */ }
            names.add(h.getName());
            sent++;
        }
        if (sent > 0) event(i, "FACILITIES_NOTIFIED", "Notified: " + String.join(", ", names));
        return view(i, true);
    }

    /** The facility's notices from AxonX, newest first. */
    public Map<String, Object> facilityNotices(Long hospitalId, int page, int size) {
        Page<IncidentFacilityNotice> p = notices.findByHospitalIdOrderByIdDesc(hospitalId,
                PageRequest.of(Math.max(0, page), Pages.cap(size)));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (IncidentFacilityNotice n : p.getContent()) {
            Map<String, Object> m = noticeView(n);
            incidents.findPlatformIncident(n.getIncidentId()).ifPresent(i -> {
                m.put("title", i.getTitle());
                m.put("severity", i.getSeverity());
                m.put("detectedAt", i.getDetectedAt());
                m.put("incidentStatus", i.getStatus());
            });
            rows.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows);
        out.put("unacknowledged", notices.countByHospitalIdAndAcknowledgedAtIsNull(hospitalId));
        out.put("totalPages", p.getTotalPages());
        return out;
    }

    @Transactional
    public Map<String, Object> acknowledge(Long hospitalId, Long noticeId) {
        IncidentFacilityNotice n = notices.findByIdAndHospitalId(noticeId, hospitalId)
                .orElseThrow(() -> new ResourceNotFoundException("Notice not found"));
        if (n.getAcknowledgedAt() == null) {
            n.setAcknowledgedAt(LocalDateTime.now(ZoneId.systemDefault()));
            n.setAcknowledgedBy(email());
            notices.save(n);
            incidents.findPlatformIncident(n.getIncidentId()).ifPresent(i ->
                    event(i, "FACILITY_ACKNOWLEDGED", "Acknowledged by facility #" + hospitalId + " (" + email() + ")"));
        }
        return noticeView(n);
    }

    // ---------- views ----------

    Map<String, Object> view(SecurityIncident i, boolean full) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.getId());
        m.put("reference", "INC-" + i.getId());
        m.put("platform", i.getHospitalId() == null);
        m.put("title", i.getTitle());
        m.put("severity", i.getSeverity());
        m.put("status", i.getStatus());
        m.put("detectedAt", i.getDetectedAt());
        m.put("personalDataAffected", i.getPersonalDataAffected());
        m.put("deadlines", deadlines(i));
        if (full) {
            m.put("description", i.getDescription());
            m.put("dataCategories", i.getDataCategories());
            m.put("affectedCount", i.getAffectedCount());
            m.put("certInRequired", i.getCertInRequired());
            m.put("certInReportedAt", i.getCertInReportedAt());
            m.put("certInReference", i.getCertInReference());
            m.put("boardReportedAt", i.getBoardReportedAt());
            m.put("boardReference", i.getBoardReference());
            m.put("principalsNotifiedAt", i.getPrincipalsNotifiedAt());
            m.put("principalsNote", i.getPrincipalsNote());
            m.put("rootCause", i.getRootCause());
            m.put("remediation", i.getRemediation());
            m.put("createdBy", i.getCreatedBy());
            m.put("closedAt", i.getClosedAt());
            List<Map<String, Object>> ev = new ArrayList<>();
            for (SecurityIncidentEvent e : events.findByIncidentIdOrderByIdAsc(i.getId())) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("type", e.getEventType());
                x.put("note", e.getNote());
                x.put("by", e.getPerformedBy());
                x.put("at", e.getPerformedAt());
                ev.add(x);
            }
            m.put("events", ev);
            if (i.getHospitalId() == null) {
                // Platform view only (Super Admin): facility names for the notices, loaded in one batch.
                List<IncidentFacilityNotice> sent = notices.findByIncidentIdOrderByIdAsc(i.getId());
                Map<Long, String> names = new java.util.HashMap<>();
                for (Hospital h : hospitals.findAllById(sent.stream().map(IncidentFacilityNotice::getHospitalId).toList())) {
                    names.put(h.getId(), h.getName());
                }
                List<Map<String, Object>> ns = new ArrayList<>();
                for (IncidentFacilityNotice n : sent) {
                    Map<String, Object> x = noticeView(n);
                    x.put("facility", names.get(n.getHospitalId()));
                    ns.add(x);
                }
                m.put("notices", ns);
            }
        }
        return m;
    }

    /** The legal clocks that apply to this incident, each PENDING, OVERDUE, ON_TIME or LATE. */
    List<Map<String, Object>> deadlines(SecurityIncident i) {
        List<Map<String, Object>> out = new ArrayList<>();
        boolean platform = i.getHospitalId() == null;
        boolean personal = Boolean.TRUE.equals(i.getPersonalDataAffected());
        if (platform && Boolean.TRUE.equals(i.getCertInRequired())) {
            out.add(deadline("CERT_IN", "Report to CERT-In", i.getDetectedAt().plus(CERT_IN), i.getCertInReportedAt()));
        }
        if (platform && personal) {
            LocalDateTime first = null;
            for (IncidentFacilityNotice n : notices.findByIncidentIdOrderByIdAsc(i.getId())) {
                if (first == null || n.getNotifiedAt().isBefore(first)) first = n.getNotifiedAt();
            }
            out.add(deadline("FACILITIES", "Tell affected facilities", i.getDetectedAt().plus(FACILITY), first));
        }
        if (!platform && personal) {
            out.add(deadline("BOARD", "Report to the Data Protection Board", i.getDetectedAt().plus(BOARD), i.getBoardReportedAt()));
            out.add(deadline("PRINCIPALS", "Tell affected patients", i.getDetectedAt().plus(BOARD), i.getPrincipalsNotifiedAt()));
        }
        return out;
    }

    static Map<String, Object> deadline(String key, String label, LocalDateTime due, LocalDateTime done) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("dueAt", due);
        m.put("doneAt", done);
        m.put(STATE, deadlineState(due, done));
        return m;
    }

    /** ON_TIME / LATE once done; PENDING / OVERDUE while not. */
    static String deadlineState(LocalDateTime due, LocalDateTime done) {
        if (done != null) return done.isAfter(due) ? "LATE" : "ON_TIME";
        return LocalDateTime.now(ZoneId.systemDefault()).isAfter(due) ? "OVERDUE" : "PENDING";
    }

    private static Map<String, Object> noticeView(IncidentFacilityNotice n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.getId());
        m.put("incidentId", n.getIncidentId());
        m.put("message", n.getMessage());
        m.put("notifiedAt", n.getNotifiedAt());
        m.put("notifiedBy", n.getNotifiedBy());
        m.put("acknowledgedAt", n.getAcknowledgedAt());
        m.put("acknowledgedBy", n.getAcknowledgedBy());
        return m;
    }

    // ---------- helpers ----------

    private SecurityIncident load(Long owner, Long id) {
        return (owner == null ? incidents.findPlatformIncident(id) : incidents.findByIdAndHospitalId(id, owner))
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
    }

    private void event(SecurityIncident i, String type, String note) {
        SecurityIncidentEvent e = new SecurityIncidentEvent();
        e.setIncidentId(i.getId());
        e.setHospitalId(i.getHospitalId());
        e.setEventType(type);
        e.setNote(note);
        e.setPerformedBy(email());
        e.setPerformedAt(LocalDateTime.now(ZoneId.systemDefault()));
        events.save(e);
    }

    private static String severity(String s) {
        String v = s == null ? "" : s.trim().toUpperCase();
        if (!SEVERITIES.contains(v)) throw new IllegalArgumentException("Choose a severity: low, medium, high or critical");
        return v;
    }

    private static Integer count(Integer n) {
        if (n == null) return null;
        if (n < 0) throw new IllegalArgumentException("The number of people affected cannot be negative");
        return n;
    }

    private static String required(String v, int min, int max, String what) {
        String t = v == null ? "" : v.trim();
        if (t.length() < min || t.length() > max) {
            throw new IllegalArgumentException("Please enter " + what + " (" + min + "-" + max + " characters)");
        }
        return t;
    }

    private static String optional(String v, int max) {
        if (v == null) return null;
        String t = v.trim();
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String abbreviate(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private String email() {
        try { return securityHelper.getCurrentUserEmail(); } catch (RuntimeException e) { return null; }
    }

    private void audit(SecurityIncident i, String action, String details) {
        try {
            auditLogService.logAction(action, "INC-" + i.getId() + ": " + details, email(), i.getHospitalId(),
                    SECURITY_INCIDENT, String.valueOf(i.getId()), null);
        } catch (Exception e) { /* best-effort */ }
    }
}
