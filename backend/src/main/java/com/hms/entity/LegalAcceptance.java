package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Evidence that one person accepted one exact version of a legal document: who, for which
 * facility, which text (content_hash), when, from where. Append-only: never updated or deleted,
 * and kept when a facility is purged.
 */
@Entity
@Table(name = "legal_acceptances",
        uniqueConstraints = @UniqueConstraint(name = "uk_legal_acceptance_doc_user",
                columnNames = {"document_id", "user_id"}),
        indexes = @Index(name = "idx_legal_acceptance_hospital", columnList = "hospital_id, document_id"))
@Data @NoArgsConstructor
public class LegalAcceptance {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "document_id", nullable = false)
    private Long documentId;
    @Column(name = "doc_type", nullable = false, length = 40)
    private String docType;
    @Column(name = "doc_version", nullable = false)
    private Integer docVersion;
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "user_email", length = 255)
    private String userEmail;
    @Column(name = "user_role", length = 40)
    private String userRole;
    /** True when a facility admin accepted a facility contract on the facility's behalf. */
    @Column(name = "on_behalf_of_facility", nullable = false)
    private Boolean onBehalfOfFacility = false;
    @Column(name = "signatory_name", length = 120)
    private String signatoryName;
    @Column(name = "signatory_designation", length = 120)
    private String signatoryDesignation;
    @Column(name = "ip_address", length = 45)
    private String ipAddress;
    @Column(name = "user_agent", length = 500)
    private String userAgent;
    @Column(name = "accepted_at", nullable = false)
    private LocalDateTime acceptedAt;
}
