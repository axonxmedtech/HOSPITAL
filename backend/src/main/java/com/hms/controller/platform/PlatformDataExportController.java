package com.hms.controller.platform;

import com.hms.entity.Hospital;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.HospitalRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.service.platform.FacilityDataExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Super Admin: download everything one facility has, as a ZIP of CSVs (the exit export promised in
 * the DPA §11). The most sensitive endpoint in the system: Super Admin only, a reason is required,
 * and the audit row is written before a byte is streamed.
 */
@RestController
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformDataExportController {

    private final HospitalRepository hospitals;
    private final FacilityDataExportService exportService;
    private final AuditLogService auditLogService;
    private final SecurityContextHelper securityHelper;

    public PlatformDataExportController(HospitalRepository hospitals, FacilityDataExportService exportService,
                                        AuditLogService auditLogService, SecurityContextHelper securityHelper) {
        this.hospitals = hospitals;
        this.exportService = exportService;
        this.auditLogService = auditLogService;
        this.securityHelper = securityHelper;
    }

    @GetMapping("/platform/hospitals/{publicId}/export")
    public ResponseEntity<StreamingResponseBody> export(@PathVariable String publicId, @RequestParam String reason,
                                                        @RequestParam(defaultValue = "true") boolean includeFiles) {
        String why = reason == null ? "" : reason.trim();
        if (why.length() < 5) throw new IllegalArgumentException("Give the reason for this export (at least 5 characters)");
        Hospital h = hospitals.findByPublicId(publicId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        String by = securityHelper.getCurrentUserEmail();
        // Written first and not best-effort: an export nobody can trace must not happen.
        auditLogService.logAction("FACILITY_DATA_EXPORTED", "Full data export of " + h.getName() + (includeFiles ? " (with uploaded files)" : ""), by, h.getId(),
                "HOSPITAL", h.getPublicId(), why.length() > 500 ? why.substring(0, 500) : why);
        StreamingResponseBody body = out -> exportService.export(h, by, out, includeFiles);
        String file = "export-" + h.getPublicId() + "-" + LocalDate.now(ZoneId.systemDefault()) + ".zip";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(body);
    }
}
