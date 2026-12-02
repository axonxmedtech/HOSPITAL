package com.hms.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** A facility's grievance officer for patient privacy (DPDP Act s.8(9), s.13), shown in its notice. */
@Entity
@Table(name = "hospital_privacy_settings",
        uniqueConstraints = @UniqueConstraint(name = "uk_hospital_privacy_settings", columnNames = "hospital_id"))
@Data @NoArgsConstructor
public class HospitalPrivacySettings {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;
    @Column(name = "grievance_officer_name", length = 120)
    private String grievanceOfficerName;
    @Column(name = "grievance_officer_email", length = 255)
    private String grievanceOfficerEmail;
    @Column(name = "grievance_officer_phone", length = 30)
    private String grievanceOfficerPhone;
    @Column(name = "updated_by", length = 255)
    private String updatedBy;
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
