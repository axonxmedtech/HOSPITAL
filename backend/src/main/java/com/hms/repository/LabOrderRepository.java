package com.hms.repository;

import com.hms.entity.LabOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LabOrderRepository extends JpaRepository<LabOrder, Long> {
    List<LabOrder> findByMedicalRecordId(Long medicalRecordId);

    /** An inpatient's investigations, newest first. */
    List<LabOrder> findByHospitalIdAndIpdAdmissionIdOrderByCreatedAtDescIdDesc(Long hospitalId, Long ipdAdmissionId);

    java.util.Optional<LabOrder> findByPublicIdAndHospitalId(String publicId, Long hospitalId);

    /**
     * OPD lab orders (not inpatient investigations): status set, optionally only one doctor's
     * consultations, an order-date window and a search over test name and patient name / phone /
     * patient number. Tenant-scoped on the order, the record and the patient.
     */
    @org.springframework.data.jpa.repository.Query("""
        SELECT o FROM LabOrder o
        WHERE o.hospitalId = :hospitalId
          AND o.ipdAdmissionId IS NULL
          AND o.status IN :statuses
          AND (:doctorId IS NULL OR o.medicalRecordId IN (SELECT m.id FROM MedicalRecord m
                                   WHERE m.hospitalId = :hospitalId AND m.doctorId = :doctorId))
          AND (:from IS NULL OR o.createdAt >= :from)
          AND (:to IS NULL OR o.createdAt < :to)
          AND (:q IS NULL
               OR LOWER(o.testName) LIKE :q
               OR o.patientId IN (SELECT p.id FROM Patient p WHERE p.hospitalId = :hospitalId
                                  AND (LOWER(p.name) LIKE :q OR p.phone LIKE :q OR LOWER(p.customId) LIKE :q)))
        """)
    org.springframework.data.domain.Page<LabOrder> searchOpd(
            @org.springframework.data.repository.query.Param("hospitalId") Long hospitalId,
            @org.springframework.data.repository.query.Param("statuses") java.util.Collection<String> statuses,
            @org.springframework.data.repository.query.Param("doctorId") Long doctorId,
            @org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from,
            @org.springframework.data.repository.query.Param("to") java.time.LocalDateTime to,
            @org.springframework.data.repository.query.Param("q") String q,
            org.springframework.data.domain.Pageable pageable);
}
