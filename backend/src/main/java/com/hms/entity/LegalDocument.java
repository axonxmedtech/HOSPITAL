package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * One version of a platform legal document (Terms of Service, DPA, Privacy Policy ...).
 *
 * <p>Platform-wide, not per facility: every client signs the same contract. A DRAFT may be edited;
 * once PUBLISHED its text is frozen (content_hash proves which words were accepted) and a change
 * is a new version. Publishing retires the previous version; nothing is ever deleted.
 */
@Entity
@Table(name = "legal_documents",
        uniqueConstraints = @UniqueConstraint(name = "uk_legal_documents_type_version",
                columnNames = {"doc_type", "version"}))
@Data @NoArgsConstructor
public class LegalDocument {
    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String RETIRED = "RETIRED";
    public static final String DISCARDED = "DISCARDED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "doc_type", nullable = false, length = 40)
    private String docType;
    @Column(nullable = false)
    private Integer version;
    @Column(nullable = false, length = 200)
    private String title;
    @Lob @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;
    @Column(name = "content_hash", length = 64)
    private String contentHash;
    @Column(nullable = false, length = 20)
    private String status = DRAFT;
    @Column(name = "change_summary", length = 500)
    private String changeSummary;
    @Column(name = "created_by", length = 255)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
    @Column(name = "published_by", length = 255)
    private String publishedBy;
    @Column(name = "published_at")
    private LocalDateTime publishedAt;
}
