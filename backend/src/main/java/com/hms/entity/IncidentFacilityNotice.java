package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AxonX telling one facility about a platform incident that affects its data (DPA §8: within 24 h),
 * and the facility acknowledging it. Never deleted.
 */
@Entity
@Table(name = "incident_facility_notices",
        uniqueConstraints = @UniqueConstraint(name = "uk_incident_facility", columnNames = {"incident_id", "hospital_id"}),
        indexes = @Index(name = "idx_incident_notices_hospital", columnList = "hospital_id, id"))
@Data @NoArgsConstructor
public class IncidentFacilityNotice {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "incident_id", nullable = false)
    private Long incidentId;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    @Column(nullable = false, length = 4000)
    private String message;
    @Column(name = "notified_by", length = 255)
    private String notifiedBy;
    @Column(name = "notified_at", nullable = false)
    private LocalDateTime notifiedAt;
    @Column(name = "acknowledged_by", length = 255)
    private String acknowledgedBy;
    @Column(name = "acknowledged_at")
    private LocalDateTime acknowledgedAt;
}
