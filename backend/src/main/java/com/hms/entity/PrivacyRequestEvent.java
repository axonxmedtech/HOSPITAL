package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One step in a privacy request's history (logged, started, completed, rejected, noted). Append-only. */
@Entity
@Table(name = "privacy_request_events",
        indexes = @Index(name = "idx_privacy_request_events_request", columnList = "hospital_id, request_id, id"))
@Data @NoArgsConstructor
public class PrivacyRequestEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    @Column(name = "request_id", nullable = false)
    private Long requestId;
    @Column(name = "from_status", length = 20)
    private String fromStatus;
    @Column(name = "to_status", nullable = false, length = 20)
    private String toStatus;
    @Column(length = 2000)
    private String note;
    @Column(name = "performed_by", length = 255)
    private String performedBy;
    @Column(name = "performed_at", nullable = false)
    private LocalDateTime performedAt;
}
