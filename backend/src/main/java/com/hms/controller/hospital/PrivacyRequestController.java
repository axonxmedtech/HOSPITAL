package com.hms.controller.hospital;

import com.hms.dto.ApiResponse;
import com.hms.service.hospital.privacy.PrivacyRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Patient rights requests and grievances (DPDP Phase 3). The desk logs them; the admin works and
 * closes them. Hospital and clinic, never pharmacy; not module-gated.
 */
@RestController
public class PrivacyRequestController {

    private static final String DESK = "hasAnyRole('HOSPITAL_ADMIN', 'RECEPTIONIST', 'DOCTOR')";

    private final PrivacyRequestService service;

    public PrivacyRequestController(PrivacyRequestService service) {
        this.service = service;
    }

    @PostMapping({"/hospital/privacy/requests", "/clinic/privacy/requests"})
    @PreAuthorize(DESK)
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody PrivacyRequestService.NewRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Request logged", service.create(req)));
    }

    @GetMapping({"/hospital/privacy/requests", "/clinic/privacy/requests"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(
            @RequestParam(defaultValue = "OPEN") String view, @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.list(view, type, page, size)));
    }

    @GetMapping({"/hospital/privacy/requests/{id}", "/clinic/privacy/requests/{id}"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.detail(id)));
    }

    @PostMapping({"/hospital/privacy/requests/{id}/status", "/clinic/privacy/requests/{id}/status"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> changeStatus(@PathVariable Long id,
                                                                         @RequestBody StatusRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Updated", service.changeStatus(id, req.status(), req.note())));
    }

    @GetMapping({"/hospital/patients/{patientId}/privacy-requests", "/clinic/patients/{patientId}/privacy-requests"})
    @PreAuthorize(DESK)
    public ResponseEntity<ApiResponse<Map<String, Object>>> forPatient(@PathVariable String patientId) {
        return ResponseEntity.ok(ApiResponse.ok(service.forPatient(patientId)));
    }

    public record StatusRequest(String status, String note) {
    }
}
