package com.hms.controller.publicapi;

import com.hms.dto.ApiResponse;
import com.hms.entity.LegalDocument;
import com.hms.exception.ResourceNotFoundException;
import com.hms.service.legal.LegalDocumentService;
import com.hms.service.legal.LegalDocumentType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The currently published legal documents, readable without signing in (privacy policy and terms
 * links on the login pages and the website). Only PUBLISHED text is ever served; drafts and
 * retired versions are not.
 */
@RestController
@RequestMapping("/api/public/legal")
public class PublicLegalController {

    private final LegalDocumentService documents;

    public PublicLegalController(LegalDocumentService documents) {
        this.documents = documents;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> index() {
        List<Map<String, Object>> out = documents.published().stream()
                .sorted(Comparator.comparing(LegalDocument::getDocType))
                .map(d -> summary(d, false)).toList();
        return ResponseEntity.ok(ApiResponse.ok(out));
    }

    @GetMapping("/{type}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> document(@PathVariable String type) {
        LegalDocumentType t = LegalDocumentType.parse(type)
                .orElseThrow(() -> new ResourceNotFoundException("No such document"));
        return ResponseEntity.ok(ApiResponse.ok(summary(documents.currentPublished(t), true)));
    }

    private static Map<String, Object> summary(LegalDocument d, boolean withContent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("docType", d.getDocType());
        m.put("label", LegalDocumentType.parse(d.getDocType()).map(LegalDocumentType::label).orElse(d.getDocType()));
        m.put("title", d.getTitle());
        m.put("version", d.getVersion());
        m.put("publishedAt", d.getPublishedAt());
        m.put("contentHash", d.getContentHash());
        if (withContent) m.put("content", d.getContent());
        return m;
    }
}
