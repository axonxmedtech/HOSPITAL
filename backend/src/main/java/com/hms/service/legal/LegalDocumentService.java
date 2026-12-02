package com.hms.service.legal;

import com.hms.entity.Hospital;
import com.hms.entity.LegalAcceptance;
import com.hms.entity.LegalDocument;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.HospitalRepository;
import com.hms.repository.LegalAcceptanceRepository;
import com.hms.repository.LegalDocumentRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.util.Pages;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * The Super Admin's side of legal documents: write a draft, publish it, see which facilities have
 * signed. Also the one place that knows the currently published set (cached; the app runs as a
 * single instance by design, see docs/deployment/SINGLE_SERVER.md).
 */
@Service
public class LegalDocumentService {

    static final int MAX_CONTENT = 200_000;
    private static final long CACHE_MILLIS = 30_000;

    private final LegalDocumentRepository documents;
    private final LegalAcceptanceRepository acceptances;
    private final HospitalRepository hospitals;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    /** Bumped on every publish so per-user "all accepted" results computed earlier stop counting. */
    private final AtomicLong generation = new AtomicLong();
    /** The published set and when it was read, swapped atomically as one value. */
    private record Snapshot(List<LegalDocument> documents, long loadedAt) {
    }

    private final AtomicReference<Snapshot> publishedCache = new AtomicReference<>();

    public LegalDocumentService(LegalDocumentRepository documents, LegalAcceptanceRepository acceptances,
                                HospitalRepository hospitals, SecurityContextHelper securityHelper,
                                AuditLogService auditLogService) {
        this.documents = documents;
        this.acceptances = acceptances;
        this.hospitals = hospitals;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    // ---------- published set (read by the gate and the acceptance service) ----------

    public long generation() {
        return generation.get();
    }

    /** Every currently published document (at most one per type). */
    public List<LegalDocument> published() {
        Snapshot cached = publishedCache.get();
        if (cached == null || System.currentTimeMillis() - cached.loadedAt() > CACHE_MILLIS) {
            cached = new Snapshot(List.copyOf(documents.findByStatus(LegalDocument.PUBLISHED)),
                    System.currentTimeMillis());
            publishedCache.set(cached);
        }
        return cached.documents();
    }

    public LegalDocument currentPublished(LegalDocumentType type) {
        return published().stream().filter(d -> type.name().equals(d.getDocType())).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(type.label() + " has not been published yet"));
    }

    private void invalidate() {
        publishedCache.set(null);
        generation.incrementAndGet();
    }

    // ---------- Super Admin authoring ----------

    public List<LegalDocument> list() {
        return documents.findAllByOrderByDocTypeAscVersionDesc();
    }

    @Transactional
    public LegalDocument createDraft(String type, String title, String content, String changeSummary) {
        LegalDocumentType t = LegalDocumentType.parse(type)
                .orElseThrow(() -> new IllegalArgumentException("Unknown document type: " + type));
        LegalDocument d = new LegalDocument();
        d.setDocType(t.name());
        d.setVersion(documents.maxVersion(t.name()) + 1);
        d.setStatus(LegalDocument.DRAFT);
        apply(d, title == null || title.isBlank() ? t.label() : title, content, changeSummary);
        d.setCreatedBy(securityHelper.getCurrentUserEmail());
        d.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        LegalDocument saved = documents.save(d);
        audit("LEGAL_DOCUMENT_DRAFTED", t.name() + " v" + saved.getVersion(), saved.getId());
        return saved;
    }

    @Transactional
    public LegalDocument updateDraft(Long id, String title, String content, String changeSummary) {
        LegalDocument d = draft(id);
        apply(d, title, content, changeSummary);
        return documents.save(d);
    }

    /** Publishes a draft: freezes its text, retires the previous version of the same type. */
    @Transactional
    public LegalDocument publish(Long id) {
        LegalDocument d = draft(id);
        documents.findFirstByDocTypeAndStatus(d.getDocType(), LegalDocument.PUBLISHED).ifPresent(old -> {
            old.setStatus(LegalDocument.RETIRED);
            documents.save(old);
        });
        d.setContentHash(sha256(d.getContent()));
        d.setStatus(LegalDocument.PUBLISHED);
        d.setPublishedBy(securityHelper.getCurrentUserEmail());
        d.setPublishedAt(LocalDateTime.now(ZoneId.systemDefault()));
        LegalDocument saved = documents.save(d);
        invalidate();
        audit("LEGAL_DOCUMENT_PUBLISHED", d.getDocType() + " v" + d.getVersion() + " sha256=" + d.getContentHash(), d.getId());
        return saved;
    }

    /** A draft that will never be published. Kept (status DISCARDED), never deleted. */
    @Transactional
    public LegalDocument discardDraft(Long id) {
        LegalDocument d = draft(id);
        d.setStatus(LegalDocument.DISCARDED);
        audit("LEGAL_DOCUMENT_DISCARDED", d.getDocType() + " v" + d.getVersion(), d.getId());
        return documents.save(d);
    }

    /**
     * For each facility: has a facility admin accepted the current version of every facility
     * contract, and who / when. Paged over facilities.
     */
    public Map<String, Object> facilityStatus(int page, int size) {
        List<LegalDocument> required = published().stream()
                .filter(d -> LegalDocumentType.parse(d.getDocType())
                        .map(t -> t.audience() == LegalDocumentType.Audience.FACILITY).orElse(false))
                .toList();
        Page<Hospital> facilities = hospitals.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Pages.cap(size)));
        List<Long> hospitalIds = facilities.getContent().stream().map(Hospital::getId).toList();
        List<Long> docIds = required.stream().map(LegalDocument::getId).toList();
        Map<Long, Map<Long, LegalAcceptance>> byHospital = new LinkedHashMap<>();
        if (!hospitalIds.isEmpty() && !docIds.isEmpty()) {
            for (LegalAcceptance a : acceptances.facilityAcceptances(hospitalIds, docIds)) {
                byHospital.computeIfAbsent(a.getHospitalId(), k -> new LinkedHashMap<>())
                        .merge(a.getDocumentId(), a, (x, y) -> x.getAcceptedAt().isBefore(y.getAcceptedAt()) ? x : y);
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Hospital h : facilities.getContent()) {
            Map<Long, LegalAcceptance> got = byHospital.getOrDefault(h.getId(), Map.of());
            List<Map<String, Object>> docs = new ArrayList<>();
            for (LegalDocument d : required) {
                LegalAcceptance a = got.get(d.getId());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("docType", d.getDocType());
                m.put("version", d.getVersion());
                m.put("accepted", a != null);
                if (a != null) {
                    m.put("acceptedAt", a.getAcceptedAt());
                    m.put("signatoryName", a.getSignatoryName());
                    m.put("signatoryDesignation", a.getSignatoryDesignation());
                    m.put("acceptedBy", a.getUserEmail());
                }
                docs.add(m);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("hospitalPublicId", h.getPublicId());
            row.put("name", h.getName());
            row.put("type", h.getType());
            row.put("active", h.getIsActive());
            row.put("allAccepted", docs.stream().allMatch(m -> Boolean.TRUE.equals(m.get("accepted"))));
            row.put("documents", docs);
            rows.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows);
        out.put("requiredDocuments", required.stream().map(d -> Map.of(
                "docType", d.getDocType(), "version", d.getVersion(), "title", d.getTitle()))
                .collect(Collectors.toList()));
        out.put("totalElements", facilities.getTotalElements());
        out.put("totalPages", facilities.getTotalPages());
        out.put("page", facilities.getNumber());
        return out;
    }

    // ---------- helpers ----------

    private LegalDocument draft(Long id) {
        return documents.findByIdAndStatus(id, LegalDocument.DRAFT)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Only a draft can be changed. A published document is frozen: create a new version."));
    }

    private static void apply(LegalDocument d, String title, String content, String changeSummary) {
        if (title != null) {
            String t = title.trim();
            if (t.isEmpty() || t.length() > 200) throw new IllegalArgumentException("Title must be 1-200 characters");
            d.setTitle(t);
        }
        if (content != null) {
            if (content.isBlank()) throw new IllegalArgumentException("The document text is empty");
            if (content.length() > MAX_CONTENT) {
                throw new IllegalArgumentException("The document text is too long (max " + MAX_CONTENT + " characters)");
            }
            d.setContent(content);
        }
        if (d.getContent() == null) throw new IllegalArgumentException("The document text is empty");
        if (changeSummary != null) {
            String s = changeSummary.trim();
            d.setChangeSummary(s.isEmpty() ? null : s.length() > 500 ? s.substring(0, 500) : s);
        }
    }

    static String sha256(String text) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void audit(String action, String details, Long id) {
        try {
            auditLogService.logAction(action, details, securityHelper.getCurrentUserEmail(), null,
                    "LEGAL_DOCUMENT", String.valueOf(id), null);
        } catch (Exception e) { /* best-effort */ }
    }
}
