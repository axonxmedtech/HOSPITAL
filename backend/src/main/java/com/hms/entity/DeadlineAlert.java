package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Bookkeeping: which compliance deadline alert was already sent, so each goes out once per stage. */
@Entity
@Table(name = "deadline_alerts",
        uniqueConstraints = @UniqueConstraint(name = "uk_deadline_alert", columnNames = {"kind", "ref_id", "stage"}))
@Data @NoArgsConstructor
public class DeadlineAlert {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    /** PRIVACY_REQUEST, INCIDENT_BOARD, INCIDENT_NOTICE */
    @Column(nullable = false, length = 30)
    private String kind;
    @Column(name = "ref_id", nullable = false)
    private Long refId;
    /** DUE_SOON or OVERDUE */
    @Column(nullable = false, length = 20)
    private String stage;
    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;
}
