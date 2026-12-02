package com.hms.controller.hospital;

import com.hms.dto.ApiResponse;
import com.hms.service.legal.LegalAcceptanceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * A staff user's legal documents: what they still have to accept, accepting, and (admin) the
 * facility's acceptance record. Shared by every tenant type; always reachable, whatever the
 * plan, the demo state or the acceptance gate (LegalAcceptanceGuardFilter exempts /legal).
 */
@RestController
@RequestMapping({"/hospital/legal", "/clinic/legal", "/pharmacy/legal"})
public class LegalAcceptanceController {

    private final LegalAcceptanceService service;

    public LegalAcceptanceController(LegalAcceptanceService service) {
        this.service = service;
    }

    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<Map<String, Object>>> pending() {
        return ResponseEntity.ok(ApiResponse.ok(service.myPending()));
    }

    @PostMapping("/accept")
    public ResponseEntity<ApiResponse<Map<String, Object>>> accept(@RequestBody AcceptRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Thank you. Your acceptance has been recorded.",
                service.accept(req.documentIds(), req.agreed(), req.signatoryName(), req.signatoryDesignation())));
    }

    @GetMapping("/acceptances")
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acceptances(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.facilityRecord(page, size)));
    }

    public record AcceptRequest(List<Long> documentIds, Boolean agreed,
                                String signatoryName, String signatoryDesignation) {
    }
}
