package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * One event in a patient's privacy-consent history: consent given, consent pending (emergency or
 * booked remotely) or consent withdrawn. Append-only; the patient's current state is the latest
 * row. Records which notice version (and its hash) the patient was shown.
 */
@Entity
@Table(name = "patient_consents",
        indexes = @Index(name = "idx_patient_consents_patient", columnList = "hospital_id, patient_id, id"))
@Data @NoArgsConstructor
public class PatientConsent {
    public static final String GIVEN = "GIVEN";
    public static final String PENDING = "PENDING";
    public static final String WITHDRAWN = "WITHDRAWN";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    @Column(name = "patient_id", nullable = false)
    private Long patientId;
    @Column(name = "notice_id")
    private Long noticeId;
    @Column(name = "notice_version")
    private Integer noticeVersion;
    @Column(name = "content_hash", length = 64)
    private String contentHash;
    @Column(nullable = false, length = 20)
    private String status;
    /** PATIENT or GUARDIAN (for GIVEN). */
    @Column(name = "given_by", length = 20)
    private String givenBy;
    @Column(name = "guardian_name", length = 120)
    private String guardianName;
    @Column(name = "guardian_relation", length = 60)
    private String guardianRelation;
    /** VERBAL (explained at the desk) or SIGNED_PAPER (printed slip signed). */
    @Column(length = 20)
    private String method;
    /** Language the notice was given in: EN, HI or MR. */
    @Column(length = 5)
    private String language;
    /** Why consent is pending (EMERGENCY, APPOINTMENT) or why it was withdrawn. */
    @Column(length = 500)
    private String note;
    @Column(name = "recorded_by", length = 255)
    private String recordedBy;
    @Column(name = "recorded_by_role", length = 40)
    private String recordedByRole;
    @Column(name = "ip_address", length = 45)
    private String ipAddress;
    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;
}
