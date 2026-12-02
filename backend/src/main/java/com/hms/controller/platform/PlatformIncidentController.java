package com.hms.controller.platform;

import com.hms.dto.ApiResponse;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Super Admin: AxonX's own security incidents (CERT-In 6 h, facilities 24 h) and facility notices. */
@RestController
@RequestMapping("/platform/incidents")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformIncidentController {

    private final IncidentService service;

    public PlatformIncidentController(IncidentService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(@RequestParam(defaultValue = "OPEN") String view,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.list(null, view, page, size)));
    }

    @GetMapping("/attention")
    public ResponseEntity<ApiResponse<Map<String, Object>>> attention() {
        return ResponseEntity.ok(ApiResponse.ok(service.platformAttention()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody IncidentService.IncidentInput in) {
        return ResponseEntity.ok(ApiResponse.ok("Incident recorded", service.create(null, in)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.detail(null, id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id,
                                                                   @RequestBody IncidentService.IncidentUpdate u) {
        return ResponseEntity.ok(ApiResponse.ok("Saved", service.update(null, id, u)));
    }

    @PostMapping("/{id}/reports")
    public ResponseEntity<ApiResponse<Map<String, Object>>> report(@PathVariable Long id, @RequestBody ReportRequest r) {
        return ResponseEntity.ok(ApiResponse.ok("Report recorded", service.recordReport(null, id, r.kind(), r.at(), r.reference())));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> note(@PathVariable Long id, @RequestBody NoteRequest r) {
        return ResponseEntity.ok(ApiResponse.ok("Note added", service.addNote(null, id, r.note())));
    }

    @PostMapping("/{id}/notify")
    public ResponseEntity<ApiResponse<Map<String, Object>>> notifyFacilities(@PathVariable Long id,
                                                                             @RequestBody NotifyRequest r) {
        return ResponseEntity.ok(ApiResponse.ok("Facilities notified",
                service.notifyFacilities(id, r.hospitalPublicIds(), r.message())));
    }

    public record ReportRequest(String kind, LocalDateTime at, String reference) {
    }

    public record NoteRequest(String note) {
    }

    public record NotifyRequest(List<String> hospitalPublicIds, String message) {
    }
}
