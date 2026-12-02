package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One step in an incident's history (reported, status change, report filed, note). Append-only. */
@Entity
@Table(name = "security_incident_events",
        indexes = @Index(name = "idx_security_incident_events", columnList = "incident_id, id"))
@Data @NoArgsConstructor
public class SecurityIncidentEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "incident_id", nullable = false)
    private Long incidentId;
    /** Copy of the incident's owner (NULL = platform), so a facility's history is scoped. */
    @Column(name = "hospital_id")
    private Long hospitalId;
    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;
    @Column(length = 4000)
    private String note;
    @Column(name = "performed_by", length = 255)
    private String performedBy;
    @Column(name = "performed_at", nullable = false)
    private LocalDateTime performedAt;
}
