package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A data principal's request to the facility (DPDP Act s.11-14): access, correction, erasure,
 * nomination, or a grievance. Tracked to a due date and closed with a written outcome; every status
 * change is kept in privacy_request_events. Never deleted.
 */
@Entity
@Table(name = "privacy_requests",
        indexes = {
                @Index(name = "idx_privacy_requests_hospital_status", columnList = "hospital_id, status, due_at"),
                @Index(name = "idx_privacy_requests_patient", columnList = "hospital_id, patient_id")
        })
@Data @NoArgsConstructor
public class PrivacyRequest {
    public static final String OPEN = "OPEN";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String COMPLETED = "COMPLETED";
    public static final String REJECTED = "REJECTED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    /** Null for a grievance from someone who is not a registered patient. */
    @Column(name = "patient_id")
    private Long patientId;
    @Column(name = "request_type", nullable = false, length = 20)
    private String type;
    @Column(nullable = false, length = 20)
    private String status = OPEN;
    @Column(name = "requester_name", nullable = false, length = 120)
    private String requesterName;
    /** SELF, or the requester's relationship to the patient. */
    @Column(name = "requester_relation", length = 60)
    private String requesterRelation;
    @Column(name = "requester_contact", length = 120)
    private String requesterContact;
    @Column(nullable = false, length = 2000)
    private String details;
    @Column(name = "nominee_name", length = 120)
    private String nomineeName;
    @Column(name = "nominee_relation", length = 60)
    private String nomineeRelation;
    @Column(name = "nominee_contact", length = 120)
    private String nomineeContact;
    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;
    @Column(name = "due_at", nullable = false)
    private LocalDateTime dueAt;
    @Column(length = 2000)
    private String resolution;
    @Column(name = "closed_by", length = 255)
    private String closedBy;
    @Column(name = "closed_at")
    private LocalDateTime closedAt;
    @Column(name = "created_by", length = 255)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
