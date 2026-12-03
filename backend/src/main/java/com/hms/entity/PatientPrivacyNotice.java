package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * One version of a facility's patient privacy notice (DPDP Act s.5), in English, Hindi and
 * Marathi. The facility is the Data Fiduciary, so the notice is per facility. A DRAFT may be
 * edited; once PUBLISHED the text is frozen (content_hash) and every consent recorded against it
 * points here. A change is a new version; nothing is deleted.
 */
@Entity
@Table(name = "patient_privacy_notices",
        uniqueConstraints = @UniqueConstraint(name = "uk_patient_notice_hospital_version",
                columnNames = {"hospital_id", "version"}))
@Data @NoArgsConstructor
public class PatientPrivacyNotice {
    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String RETIRED = "RETIRED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    @Column(nullable = false)
    private Integer version;
    @Lob @Column(name = "content_en", nullable = false, columnDefinition = "LONGTEXT")
    private String contentEn;
    @Lob @Column(name = "content_hi", columnDefinition = "LONGTEXT")
    private String contentHi;
    @Lob @Column(name = "content_mr", columnDefinition = "LONGTEXT")
    private String contentMr;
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
