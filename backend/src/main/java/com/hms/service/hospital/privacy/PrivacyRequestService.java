package com.hms.service.hospital.privacy;

import com.hms.entity.Patient;
import com.hms.entity.PrivacyRequest;
import com.hms.entity.PrivacyRequestEvent;
import com.hms.exception.ResourceNotFoundException;
import com.hms.exception.UnauthorizedException;
import com.hms.repository.PatientRepository;
import com.hms.repository.PrivacyRequestEventRepository;
import com.hms.repository.PrivacyRequestRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.util.Pages;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Data principals' requests and grievances (DPDP Act s.11-14, Rules r.14). A tracker with a due
 * date and a written outcome — it never deletes records itself: patient, clinical and billing rows
 * are kept by law, so an erasure request is decided and documented by the admin.
 */
@Service
public class PrivacyRequestService {

    public static final String NOMINATION = "NOMINATION";
    public static final Set<String> TYPES = Set.of("ACCESS", "CORRECTION", "ERASURE", NOMINATION, "GRIEVANCE");
    static final Set<String> ACTIVE = Set.of(PrivacyRequest.OPEN, PrivacyRequest.IN_PROGRESS);
    static final Set<String> CLOSED = Set.of(PrivacyRequest.COMPLETED, PrivacyRequest.REJECTED);
    static final Set<String> ALL = Set.of(PrivacyRequest.OPEN, PrivacyRequest.IN_PROGRESS,
            PrivacyRequest.COMPLETED, PrivacyRequest.REJECTED);
    /** DPDP Rules r.14: grievances answered within a period not exceeding ninety days. */
    public static final int DUE_DAYS = 90;

    private final PrivacyRequestRepository requests;
    private final PrivacyRequestEventRepository events;
    private final PatientRepository patients;
    private final PatientConsentService consentService;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    public PrivacyRequestService(PrivacyRequestRepository requests, PrivacyRequestEventRepository events,
                                 PatientRepository patients, PatientConsentService consentService,
                                 SecurityContextHelper securityHelper, AuditLogService auditLogService) {
        this.requests = requests;
        this.events = events;
        this.patients = patients;
        this.consentService = consentService;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    public record NewRequest(String patientId, String type, String requesterName, String requesterRelation,
                             String requesterContact, String details, String nomineeName,
                             String nomineeRelation, String nomineeContact) {
    }

    // ---------- create ----------

    @Transactional
    public Map<String, Object> create(NewRequest r) {
        Long hospitalId = requireHospitalId();
        if (r == null) throw new IllegalArgumentException("No request details");
        String type = r.type() == null ? "" : r.type().trim().toUpperCase();
        if (!TYPES.contains(type)) throw new IllegalArgumentException("Choose the kind of request");
        Patient patient = null;
        if (r.patientId() != null && !r.patientId().isBlank()) {
            patient = consentService.patient(r.patientId().trim());
        } else if (!"GRIEVANCE".equals(type)) {
            throw new IllegalArgumentException("Choose the patient this request is about");
        }
        PrivacyRequest q = new PrivacyRequest();
        q.setHospitalId(hospitalId);
        q.setPatientId(patient == null ? null : patient.getId());
        q.setType(type);
        q.setStatus(PrivacyRequest.OPEN);
        q.setRequesterName(required(r.requesterName(), 2, 120, "the requester's name"));
        q.setRequesterRelation(optional(r.requesterRelation(), 60));
        q.setRequesterContact(optional(r.requesterContact(), 120));
        q.setDetails(required(r.details(), 3, 2000, "what is being asked"));
        if (NOMINATION.equals(type)) {
            q.setNomineeName(required(r.nomineeName(), 2, 120, "the nominee's name"));
            q.setNomineeRelation(required(r.nomineeRelation(), 2, 60, "the nominee's relationship"));
            q.setNomineeContact(optional(r.nomineeContact(), 120));
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        q.setReceivedAt(now);
        q.setDueAt(now.plusDays(DUE_DAYS));
        q.setCreatedBy(securityHelper.getCurrentUserEmail());
        q.setCreatedAt(now);
        PrivacyRequest saved = requests.save(q);
        event(saved, null, PrivacyRequest.OPEN, "Request logged");
        audit("PRIVACY_REQUEST_LOGGED", type + " from " + saved.getRequesterName(), saved);
        return view(saved, true);
    }

    // ---------- work it ----------

    /**
     * Moves a request on: OPEN -> IN_PROGRESS -> COMPLETED | REJECTED (COMPLETED / REJECTED are final
     * and need a written outcome). The same status with a note adds a note to the history.
     */
    @Transactional
    public Map<String, Object> changeStatus(Long id, String status, String note) {
        PrivacyRequest q = load(id);
        String to = status == null ? "" : status.trim().toUpperCase();
        if (!ALL.contains(to)) throw new IllegalArgumentException("Unknown status");
        String from = q.getStatus();
        if (CLOSED.contains(from)) throw new IllegalArgumentException("This request is already closed");
        String n = optional(note, 2000);
        if (to.equals(from)) {
            if (n == null) throw new IllegalArgumentException("Write the note to add");
            event(q, from, to, n);
            return view(q, true);
        }
        if (PrivacyRequest.OPEN.equals(to)) throw new IllegalArgumentException("A request cannot be reopened");
        if (CLOSED.contains(to)) {
            if (n == null || n.length() < 3) {
                throw new IllegalArgumentException(PrivacyRequest.REJECTED.equals(to)
                        ? "Write why the request is refused (e.g. the law requires the record to be kept)"
                        : "Write what was done for the requester");
            }
            q.setResolution(n);
            q.setClosedBy(securityHelper.getCurrentUserEmail());
            q.setClosedAt(LocalDateTime.now(ZoneId.systemDefault()));
        }
        q.setStatus(to);
        PrivacyRequest saved = requests.save(q);
        event(saved, from, to, n);
        audit("PRIVACY_REQUEST_" + to, saved.getType() + (n == null ? "" : ": " + abbreviate(n)), saved);
        return view(saved, true);
    }

    // ---------- read ----------

    /** The facility's queue. view: OPEN (open + in progress), OVERDUE, CLOSED, ALL. */
    public Map<String, Object> list(String view, String type, int page, int size) {
        Long hospitalId = requireHospitalId();
        String v = view == null ? "OPEN" : view.trim().toUpperCase();
        Set<String> statuses = switch (v) {
            case "CLOSED" -> CLOSED;
            case "ALL" -> ALL;
            default -> ACTIVE;
        };
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String t = type == null || type.isBlank() ? null : type.trim().toUpperCase();
        Page<PrivacyRequest> p = requests.search(hospitalId, statuses, t, "OVERDUE".equals(v) ? now : null,
                PageRequest.of(Math.max(0, page), Pages.cap(size)));
        Map<Long, Patient> byId = patientsFor(hospitalId, p.getContent());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PrivacyRequest q : p.getContent()) rows.add(view(q, byId.get(q.getPatientId()), false));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows);
        out.put("totalElements", p.getTotalElements());
        out.put("totalPages", p.getTotalPages());
        out.put("page", p.getNumber());
        out.put("openCount", requests.countByHospitalIdAndStatusIn(hospitalId, ACTIVE));
        out.put("overdueCount", requests.countByHospitalIdAndStatusInAndDueAtBefore(hospitalId, ACTIVE, now));
        return out;
    }

    public Map<String, Object> detail(Long id) {
        return view(load(id), true);
    }

    /** A patient's requests, and their current nominee (the latest completed nomination). */
    public Map<String, Object> forPatient(String patientId) {
        Patient p = consentService.patient(patientId);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PrivacyRequest q : requests.findByHospitalIdAndPatientIdOrderByIdDesc(p.getHospitalId(), p.getId())) {
            rows.add(view(q, p, false));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requests", rows);
        out.put("nominee", requests.findFirstByHospitalIdAndPatientIdAndTypeAndStatusOrderByClosedAtDesc(
                p.getHospitalId(), p.getId(), NOMINATION, PrivacyRequest.COMPLETED).map(n -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("name", n.getNomineeName());
                    m.put("relation", n.getNomineeRelation());
                    m.put("contact", n.getNomineeContact());
                    m.put("since", n.getClosedAt());
                    return m;
                }).orElse(null));
        return out;
    }

    // ---------- helpers ----------

    private PrivacyRequest load(Long id) {
        return requests.findByIdAndHospitalId(id, requireHospitalId())
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
    }

    private Map<Long, Patient> patientsFor(Long hospitalId, List<PrivacyRequest> rows) {
        Map<Long, Patient> out = new HashMap<>();
        for (PrivacyRequest q : rows) {
            if (q.getPatientId() != null && !out.containsKey(q.getPatientId())) {
                patients.findByIdAndHospitalId(q.getPatientId(), hospitalId).ifPresent(p -> out.put(p.getId(), p));
            }
        }
        return out;
    }

    private Map<String, Object> view(PrivacyRequest q, boolean withEvents) {
        Patient p = q.getPatientId() == null ? null
                : patients.findByIdAndHospitalId(q.getPatientId(), q.getHospitalId()).orElse(null);
        return view(q, p, withEvents);
    }

    private Map<String, Object> view(PrivacyRequest q, Patient p, boolean withEvents) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", q.getId());
        m.put("type", q.getType());
        m.put("status", q.getStatus());
        m.put("patientPublicId", p == null ? null : p.getPublicId());
        m.put("patientName", p == null ? null : p.getName());
        m.put("patientCustomId", p == null ? null : p.getCustomId());
        m.put("requesterName", q.getRequesterName());
        m.put("requesterRelation", q.getRequesterRelation());
        m.put("requesterContact", q.getRequesterContact());
        m.put("details", q.getDetails());
        m.put("nomineeName", q.getNomineeName());
        m.put("nomineeRelation", q.getNomineeRelation());
        m.put("nomineeContact", q.getNomineeContact());
        m.put("receivedAt", q.getReceivedAt());
        m.put("dueAt", q.getDueAt());
        m.put("overdue", ACTIVE.contains(q.getStatus()) && q.getDueAt().isBefore(LocalDateTime.now(ZoneId.systemDefault())));
        m.put("resolution", q.getResolution());
        m.put("closedBy", q.getClosedBy());
        m.put("closedAt", q.getClosedAt());
        m.put("createdBy", q.getCreatedBy());
        if (withEvents) {
            List<Map<String, Object>> ev = new ArrayList<>();
            for (PrivacyRequestEvent e : events.findByHospitalIdAndRequestIdOrderByIdAsc(q.getHospitalId(), q.getId())) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("fromStatus", e.getFromStatus());
                x.put("toStatus", e.getToStatus());
                x.put("note", e.getNote());
                x.put("performedBy", e.getPerformedBy());
                x.put("performedAt", e.getPerformedAt());
                ev.add(x);
            }
            m.put("events", ev);
        }
        return m;
    }

    private void event(PrivacyRequest q, String from, String to, String note) {
        PrivacyRequestEvent e = new PrivacyRequestEvent();
        e.setHospitalId(q.getHospitalId());
        e.setRequestId(q.getId());
        e.setFromStatus(from);
        e.setToStatus(to);
        e.setNote(note);
        e.setPerformedBy(securityHelper.getCurrentUserEmail());
        e.setPerformedAt(LocalDateTime.now(ZoneId.systemDefault()));
        events.save(e);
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

    private static String abbreviate(String s) {
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }

    private Long requireHospitalId() {
        Long h = securityHelper.getCurrentHospitalId();
        if (h == null) throw new UnauthorizedException("Hospital ID not found");
        return h;
    }

    private void audit(String action, String details, PrivacyRequest q) {
        try {
            auditLogService.logAction(action, details, securityHelper.getCurrentUserEmail(), q.getHospitalId(),
                    "PRIVACY_REQUEST", String.valueOf(q.getId()), null);
        } catch (Exception e) { /* best-effort */ }
    }
}
