package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A security incident / personal-data breach. hospital_id NULL = an AxonX (platform) incident,
 * worked by the Super Admin; set = the facility's own incident, worked by its admin. The legal
 * clocks run from detected_at (CERT-In 6 h, facility 24 h, Data Protection Board 72 h). Every
 * change is also written to security_incident_events. Never deleted.
 */
@Entity
@Table(name = "security_incidents",
        indexes = @Index(name = "idx_security_incidents_owner", columnList = "hospital_id, status"))
@Data @NoArgsConstructor
public class SecurityIncident {
    public static final String OPEN = "OPEN";
    public static final String CONTAINED = "CONTAINED";
    public static final String RESOLVED = "RESOLVED";
    public static final String CLOSED = "CLOSED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id")
    private Long hospitalId;
    @Column(nullable = false, length = 200)
    private String title;
    @Column(nullable = false, length = 4000)
    private String description;
    /** LOW, MEDIUM, HIGH, CRITICAL */
    @Column(nullable = false, length = 10)
    private String severity;
    @Column(nullable = false, length = 20)
    private String status = OPEN;
    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;
    @Column(name = "personal_data_affected", nullable = false)
    private Boolean personalDataAffected = false;
    @Column(name = "data_categories", length = 500)
    private String dataCategories;
    @Column(name = "affected_count")
    private Integer affectedCount;
    /** Platform incidents: whether it is a cyber incident reportable to CERT-In. */
    @Column(name = "cert_in_required", nullable = false)
    private Boolean certInRequired = false;
    @Column(name = "cert_in_reported_at")
    private LocalDateTime certInReportedAt;
    @Column(name = "cert_in_reference", length = 120)
    private String certInReference;
    @Column(name = "board_reported_at")
    private LocalDateTime boardReportedAt;
    @Column(name = "board_reference", length = 120)
    private String boardReference;
    @Column(name = "principals_notified_at")
    private LocalDateTime principalsNotifiedAt;
    @Column(name = "principals_note", length = 1000)
    private String principalsNote;
    @Column(name = "root_cause", length = 4000)
    private String rootCause;
    @Column(length = 4000)
    private String remediation;
    @Column(name = "created_by", length = 255)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
    @Column(name = "closed_by", length = 255)
    private String closedBy;
    @Column(name = "closed_at")
    private LocalDateTime closedAt;
}
