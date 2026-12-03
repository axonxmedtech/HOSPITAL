package com.hms.service.legal;

import com.hms.entity.LegalAcceptance;
import com.hms.entity.LegalDocument;
import com.hms.exception.UnauthorizedException;
import com.hms.repository.LegalAcceptanceRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.util.ClientIp;
import com.hms.util.Pages;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The tenant side of legal documents: what the signed-in user still has to accept, recording
 * their acceptance, and the facility's own acceptance record.
 *
 * <p>Who must accept what (LegalDocumentType.Audience):
 * <ul>
 *   <li>USER documents: every staff login, for themselves.</li>
 *   <li>FACILITY documents: the facility admin, once per facility, signing for it. Only the admin
 *       is held up by these, so the staff's work never waits on an admin who has not logged in.</li>
 * </ul>
 * A type with nothing published requires nothing.
 */
@Service
public class LegalAcceptanceService {

    static final String HOSPITAL_ADMIN = "HOSPITAL_ADMIN";

    private final LegalDocumentService documentService;
    private final LegalAcceptanceRepository acceptances;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    /** userId -> document generation at which this user was found to have nothing outstanding. */
    private final Map<Long, Long> clearAt = new ConcurrentHashMap<>();

    public LegalAcceptanceService(LegalDocumentService documentService, LegalAcceptanceRepository acceptances,
                                  SecurityContextHelper securityHelper, AuditLogService auditLogService) {
        this.documentService = documentService;
        this.acceptances = acceptances;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    /** Published documents this role has to have accepted. */
    List<LegalDocument> requiredFor(String role) {
        boolean admin = HOSPITAL_ADMIN.equals(role);
        List<LegalDocument> out = new ArrayList<>();
        for (LegalDocument d : documentService.published()) {
            LegalDocumentType.Audience a = LegalDocumentType.parse(d.getDocType())
                    .map(LegalDocumentType::audience).orElse(LegalDocumentType.Audience.PUBLIC);
            if (a == LegalDocumentType.Audience.USER || (admin && a == LegalDocumentType.Audience.FACILITY)) {
                out.add(d);
            }
        }
        return out;
    }

    /** Documents the given user still has to accept (empty when none are published). */
    public List<LegalDocument> pendingFor(Long userId, Long hospitalId, String role) {
        List<LegalDocument> required = requiredFor(role);
        if (required.isEmpty() || userId == null || hospitalId == null) return List.of();
        List<Long> userDocs = new ArrayList<>();
        List<Long> facilityDocs = new ArrayList<>();
        for (LegalDocument d : required) {
            if (isFacility(d)) facilityDocs.add(d.getId()); else userDocs.add(d.getId());
        }
        Set<Long> done = new HashSet<>();
        if (!userDocs.isEmpty()) done.addAll(acceptances.acceptedByUser(userId, userDocs));
        if (!facilityDocs.isEmpty()) done.addAll(acceptances.acceptedForFacility(hospitalId, facilityDocs));
        return required.stream().filter(d -> !done.contains(d.getId())).toList();
    }

    /**
     * Fast check for the request gate. A user found clear stays clear until a new version is
     * published (the generation moves on); a user with something outstanding is re-checked on
     * every write, so accepting takes effect immediately.
     */
    public boolean hasPending(Long userId, Long hospitalId, String role) {
        if (userId == null || hospitalId == null) return false;
        long gen = documentService.generation();
        Long clear = clearAt.get(userId);
        if (clear != null && clear == gen) return false;
        boolean pending = !pendingFor(userId, hospitalId, role).isEmpty();
        if (!pending) clearAt.put(userId, gen);
        return pending;
    }

    /** The signed-in user's outstanding documents, with their text, for the acceptance screen. */
    public Map<String, Object> myPending() {
        Long hospitalId = requireHospitalId();
        String role = securityHelper.getCurrentUserRole();
        List<Map<String, Object>> docs = new ArrayList<>();
        for (LegalDocument d : pendingFor(securityHelper.getCurrentUserId(), hospitalId, role)) {
            Map<String, Object> m = view(d);
            m.put("content", d.getContent());
            m.put("onBehalfOfFacility", isFacility(d));
            docs.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("documents", docs);
        out.put("signatoryRequired", docs.stream().anyMatch(m -> Boolean.TRUE.equals(m.get("onBehalfOfFacility"))));
        return out;
    }

    /**
     * Records the signed-in user's acceptance of the listed documents. Each must be a currently
     * published document this user is required to accept; already-accepted ones are skipped, so a
     * retried click is harmless.
     */
    @Transactional
    public Map<String, Object> accept(Collection<Long> documentIds, Boolean agreed,
                                      String signatoryName, String signatoryDesignation) {
        Long hospitalId = requireHospitalId();
        Long userId = securityHelper.getCurrentUserId();
        String role = securityHelper.getCurrentUserRole();
        if (!Boolean.TRUE.equals(agreed)) {
            throw new IllegalArgumentException("Please tick the box to confirm you have read and agree");
        }
        if (documentIds == null || documentIds.isEmpty()) {
            throw new IllegalArgumentException("No document selected");
        }
        Map<Long, LegalDocument> pending = new LinkedHashMap<>();
        for (LegalDocument d : pendingFor(userId, hospitalId, role)) pending.put(d.getId(), d);
        Set<Long> requiredIds = new HashSet<>();
        for (LegalDocument d : requiredFor(role)) requiredIds.add(d.getId());

        List<LegalDocument> toRecord = new ArrayList<>();
        for (Long id : new java.util.LinkedHashSet<>(documentIds)) {
            if (!requiredIds.contains(id)) {
                // Not current, not published, or a facility contract for a non-admin.
                throw new IllegalArgumentException("This document is not one you are asked to accept. "
                        + "Please reload the page: a newer version may have been published.");
            }
            LegalDocument d = pending.get(id);
            if (d != null) toRecord.add(d);
        }

        boolean signsForFacility = toRecord.stream().anyMatch(this::isFacility);
        String name = null;
        String designation = null;
        if (signsForFacility) {
            if (!HOSPITAL_ADMIN.equals(role)) throw new AccessDeniedException("Only the facility admin can sign for the facility");
            name = required(signatoryName, "your full name");
            designation = required(signatoryDesignation, "your designation");
        }

        String ip = ClientIp.current();
        String ua = userAgent();
        String email = securityHelper.getCurrentUserEmail();
        int recorded = 0;
        for (LegalDocument d : toRecord) {
            LegalAcceptance a = new LegalAcceptance();
            a.setDocumentId(d.getId());
            a.setDocType(d.getDocType());
            a.setDocVersion(d.getVersion());
            a.setContentHash(d.getContentHash());
            a.setHospitalId(hospitalId);
            a.setUserId(userId);
            a.setUserEmail(email);
            a.setUserRole(role);
            a.setOnBehalfOfFacility(isFacility(d));
            a.setSignatoryName(isFacility(d) ? name : null);
            a.setSignatoryDesignation(isFacility(d) ? designation : null);
            a.setIpAddress(ip);
            a.setUserAgent(ua);
            a.setAcceptedAt(LocalDateTime.now(ZoneId.systemDefault()));
            // A concurrent duplicate (double click racing itself) hits uk_legal_acceptance_doc_user
            // and fails; the retry then finds the document already accepted and records nothing.
            acceptances.save(a);
            recorded++;
            audit(d, a, email, hospitalId);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("recorded", recorded);
        out.put("remaining", pendingFor(userId, hospitalId, role).size());
        return out;
    }

    /** The facility's own acceptance record (admin): every acceptance by anyone at this facility. */
    public Map<String, Object> facilityRecord(int page, int size) {
        Long hospitalId = requireHospitalId();
        Page<LegalAcceptance> p = acceptances.findByHospitalIdOrderByAcceptedAtDesc(
                hospitalId, PageRequest.of(page, Pages.cap(size)));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LegalAcceptance a : p.getContent()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("docType", a.getDocType());
            m.put("docLabel", LegalDocumentType.parse(a.getDocType()).map(LegalDocumentType::label).orElse(a.getDocType()));
            m.put("version", a.getDocVersion());
            m.put("contentHash", a.getContentHash());
            m.put("userEmail", a.getUserEmail());
            m.put("userRole", a.getUserRole());
            m.put("onBehalfOfFacility", a.getOnBehalfOfFacility());
            m.put("signatoryName", a.getSignatoryName());
            m.put("signatoryDesignation", a.getSignatoryDesignation());
            m.put("ipAddress", a.getIpAddress());
            m.put("acceptedAt", a.getAcceptedAt());
            rows.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows);
        out.put("totalElements", p.getTotalElements());
        out.put("totalPages", p.getTotalPages());
        out.put("page", p.getNumber());
        return out;
    }

    static Map<String, Object> view(LegalDocument d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("docType", d.getDocType());
        m.put("label", LegalDocumentType.parse(d.getDocType()).map(LegalDocumentType::label).orElse(d.getDocType()));
        m.put("version", d.getVersion());
        m.put("title", d.getTitle());
        m.put("contentHash", d.getContentHash());
        m.put("changeSummary", d.getChangeSummary());
        m.put("publishedAt", d.getPublishedAt());
        return m;
    }

    private boolean isFacility(LegalDocument d) {
        return LegalDocumentType.parse(d.getDocType())
                .map(t -> t.audience() == LegalDocumentType.Audience.FACILITY).orElse(false);
    }

    private static String required(String value, String what) {
        String v = value == null ? "" : value.trim();
        if (v.length() < 2 || v.length() > 120) {
            throw new IllegalArgumentException("Please enter " + what + " (2-120 characters) to sign for the facility");
        }
        return v;
    }

    private static String userAgent() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return null;
        String ua = attrs.getRequest().getHeader("User-Agent");
        return ua == null || ua.length() <= 500 ? ua : ua.substring(0, 500);
    }

    private Long requireHospitalId() {
        Long h = securityHelper.getCurrentHospitalId();
        if (h == null) throw new UnauthorizedException("Hospital ID not found");
        return h;
    }

    private void audit(LegalDocument d, LegalAcceptance a, String email, Long hospitalId) {
        try {
            String details = d.getDocType() + " v" + d.getVersion() + " sha256=" + d.getContentHash()
                    + (Boolean.TRUE.equals(a.getOnBehalfOfFacility())
                    ? " signed for the facility by " + a.getSignatoryName() + " (" + a.getSignatoryDesignation() + ")" : "");
            auditLogService.logAction("LEGAL_TERMS_ACCEPTED", details, email, hospitalId,
                    "LEGAL_DOCUMENT", String.valueOf(d.getId()), null);
        } catch (Exception e) { /* best-effort */ }
    }
}
