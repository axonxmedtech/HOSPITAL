package com.hms.controller.hospital;

import com.hms.security.RequireModule;
import com.hms.service.hospital.OpdLabOrderService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/**
 * Results for the lab tests advised at OPD consultations, for hospitals and clinics. The list
 * stays readable after OPD is withdrawn; recording and cancelling need OPD.
 */
@RestController
@RequestMapping({"/hospital/lab-orders", "/clinic/lab-orders"})
public class OpdLabOrderController {

    private static final String DESK_AND_DOCTOR = "hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR', 'RECEPTIONIST')";

    private final OpdLabOrderService service;

    public OpdLabOrderController(OpdLabOrderService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(DESK_AND_DOCTOR)
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false, defaultValue = "PENDING") String view,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(view, from, to, search, page, size));
    }

    /** Body: {"result": "..."}. */
    @PostMapping("/{publicId}/result")
    @PreAuthorize(DESK_AND_DOCTOR)
    @RequireModule("OPD")
    public ResponseEntity<Map<String, Object>> result(@PathVariable("publicId") String publicId,
                                                      @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(service.recordResult(publicId, body == null ? null : body.get("result")));
    }

    /** Body: {"reason": "..."}. */
    @PostMapping("/{publicId}/cancel")
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR')")
    @RequireModule("OPD")
    public ResponseEntity<Map<String, Object>> cancel(@PathVariable("publicId") String publicId,
                                                      @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(service.cancel(publicId, body == null ? null : body.get("reason")));
    }
}
