package com.hms.controller.hospital;

import com.hms.controller.platform.PlatformIncidentController.NoteRequest;
import com.hms.controller.platform.PlatformIncidentController.ReportRequest;
import com.hms.dto.ApiResponse;
import com.hms.exception.UnauthorizedException;
import com.hms.security.SecurityContextHelper;
import com.hms.service.security.IncidentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Facility admin: the facility's own breach register (Data Protection Board 72 h, affected people
 * without delay) and the security notices AxonX sent it. Every tenant type processes personal data,
 * so hospital, clinic and pharmacy alike; not module-gated.
 */
@RestController
@RequestMapping({"/hospital/incidents", "/clinic/incidents", "/pharmacy/incidents"})
@PreAuthorize("hasRole('HOSPITAL_ADMIN')")
public class HospitalIncidentController {

    private final IncidentService service;
    private final SecurityContextHelper securityHelper;

    public HospitalIncidentController(IncidentService service, SecurityContextHelper securityHelper) {
        this.service = service;
        this.securityHelper = securityHelper;
    }

    private Long me() {
        Long h = securityHelper.getCurrentHospitalId();
        if (h == null) throw new UnauthorizedException("Hospital ID not found");
        return h;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(@RequestParam(defaultValue = "OPEN") String view,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.list(me(), view, page, size)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody IncidentService.IncidentInput in) {
        return ResponseEntity.ok(ApiResponse.ok("Incident recorded", service.create(me(), in)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.detail(me(), id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id,
                                                                   @RequestBody IncidentService.IncidentUpdate u) {
        return ResponseEntity.ok(ApiResponse.ok("Saved", service.update(me(), id, u)));
    }

    @PostMapping("/{id}/reports")
    public ResponseEntity<ApiResponse<Map<String, Object>>> report(@PathVariable Long id, @RequestBody ReportRequest r) {
        return ResponseEntity.ok(ApiResponse.ok("Report recorded", service.recordReport(me(), id, r.kind(), r.at(), r.reference())));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> note(@PathVariable Long id, @RequestBody NoteRequest r) {
        return ResponseEntity.ok(ApiResponse.ok("Note added", service.addNote(me(), id, r.note())));
    }

    @GetMapping("/notices")
    public ResponseEntity<ApiResponse<Map<String, Object>>> notices(@RequestParam(defaultValue = "0") int page,
                                                                    @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.facilityNotices(me(), page, size)));
    }

    @PostMapping("/notices/{noticeId}/acknowledge")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acknowledge(@PathVariable Long noticeId) {
        return ResponseEntity.ok(ApiResponse.ok("Acknowledged", service.acknowledge(me(), noticeId)));
    }
}
