package com.hms.controller.platform;

import com.hms.dto.ApiResponse;
import com.hms.entity.LegalDocument;
import com.hms.service.legal.LegalDocumentService;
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

import java.util.List;
import java.util.Map;

/** Super Admin: write and publish the platform's legal documents; see which facilities signed. */
@RestController
@RequestMapping("/platform/legal")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformLegalController {

    private final LegalDocumentService service;

    public PlatformLegalController(LegalDocumentService service) {
        this.service = service;
    }

    @GetMapping("/documents")
    public ResponseEntity<ApiResponse<List<LegalDocument>>> list() {
        return ResponseEntity.ok(ApiResponse.ok(service.list()));
    }

    @PostMapping("/documents")
    public ResponseEntity<ApiResponse<LegalDocument>> create(@RequestBody DocumentRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Draft saved",
                service.createDraft(req.docType(), req.title(), req.content(), req.changeSummary())));
    }

    @PutMapping("/documents/{id}")
    public ResponseEntity<ApiResponse<LegalDocument>> update(@PathVariable Long id, @RequestBody DocumentRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Draft saved",
                service.updateDraft(id, req.title(), req.content(), req.changeSummary())));
    }

    @PostMapping("/documents/{id}/publish")
    public ResponseEntity<ApiResponse<LegalDocument>> publish(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Published. Users will be asked to accept it at their next action.",
                service.publish(id)));
    }

    @PostMapping("/documents/{id}/discard")
    public ResponseEntity<ApiResponse<LegalDocument>> discard(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Draft discarded", service.discardDraft(id)));
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> status(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.facilityStatus(page, size)));
    }

    public record DocumentRequest(String docType, String title, String content, String changeSummary) {
    }
}
