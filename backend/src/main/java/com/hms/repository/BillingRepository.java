package com.hms.repository;

import com.hms.entity.Billing;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BillingRepository extends JpaRepository<Billing, Long> {
    boolean existsByHospitalIdAndCustomId(Long hospitalId, String customId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE Billing b SET b.customId = :customId WHERE b.id = :id AND b.hospitalId = :hospitalId")
    int updateCustomId(@org.springframework.data.repository.query.Param("hospitalId") Long hospitalId,
                       @org.springframework.data.repository.query.Param("id") Long id,
                       @org.springframework.data.repository.query.Param("customId") String customId);

    @org.springframework.data.jpa.repository.Query("SELECT MAX(b.id) FROM Billing b WHERE b.hospitalId = :hospitalId")
    Long findMaxIdByHospitalId(@org.springframework.data.repository.query.Param("hospitalId") Long hospitalId);

    java.util.Optional<Billing> findByIdAndHospitalId(Long id, Long hospitalId);

    /**
     * Tenant-scoped, row-locked read of one bill.
     *
     * <p>Used by the payment path so that reading the collected total and inserting the new
     * payment happen under a lock on the bill. Without it two concurrent /pay calls -- a
     * double-clicked "Paid" button, or a client retry after a timeout -- both read the same
     * "already paid" figure, both conclude the amount fits inside the outstanding balance, and
     * both insert. The patient is then charged twice.
     *
     * <p>hospital_id is part of the predicate so a foreign bill is not merely rejected later but
     * never loaded at all.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Billing b WHERE b.id = :id AND b.hospitalId = :hospitalId")
    java.util.Optional<Billing> findByIdAndHospitalIdForUpdate(
            @org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("hospitalId") Long hospitalId);
    Page<Billing> findByHospitalId(Long hospitalId, Pageable pageable);

    List<Billing> findByHospitalId(Long hospitalId);

    Page<Billing> findByHospitalIdAndPaymentStatus(Long hospitalId, String paymentStatus, Pageable pageable);

    Page<Billing> findByHospitalIdAndPaymentStatusIn(Long hospitalId, java.util.Collection<String> paymentStatuses, Pageable pageable);

    @Query("""
                SELECT b FROM Billing b
                JOIN Patient p ON b.patientId = p.id
                WHERE b.hospitalId = :hospitalId
                  AND (LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                       OR LOWER(b.customId) LIKE LOWER(CONCAT('%', :search, '%')))
                ORDER BY b.createdAt DESC
            """)
    Page<Billing> searchBillings(Long hospitalId, String search, Pageable pageable);

    /**
     * The bills list with every filter in one query — optional category (OPD / IPD), payment
     * status, search (patient name / bill no.) and a bill-date window — so paging and totals
     * stay correct however many bills a hospital has.
     */
    @Query("""
                SELECT b FROM Billing b
                LEFT JOIN Patient p ON b.patientId = p.id
                WHERE b.hospitalId = :hospitalId
                  AND (:anyCategory = true OR UPPER(b.billingType) = :category)
                  AND (:anyStatus = true OR UPPER(b.paymentStatus) IN :statuses)
                  AND (:search = ''
                       OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                       OR LOWER(b.customId) LIKE LOWER(CONCAT('%', :search, '%')))
                  AND (:from IS NULL OR b.createdAt >= :from)
                  AND (:to IS NULL OR b.createdAt < :to)
                ORDER BY b.createdAt DESC
            """)
    Page<Billing> findFiltered(@org.springframework.data.repository.query.Param("hospitalId") Long hospitalId,
                               @org.springframework.data.repository.query.Param("anyCategory") boolean anyCategory,
                               @org.springframework.data.repository.query.Param("category") String category,
                               @org.springframework.data.repository.query.Param("anyStatus") boolean anyStatus,
                               @org.springframework.data.repository.query.Param("statuses") java.util.Collection<String> statuses,
                               @org.springframework.data.repository.query.Param("search") String search,
                               @org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from,
                               @org.springframework.data.repository.query.Param("to") java.time.LocalDateTime to,
                               Pageable pageable);

    /** searchBillings with the payment-status filter applied in the query, so paging is correct. */
    @Query("""
                SELECT b FROM Billing b
                JOIN Patient p ON b.patientId = p.id
                WHERE b.hospitalId = :hospitalId
                  AND UPPER(b.paymentStatus) IN :statuses
                  AND (LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                       OR LOWER(b.customId) LIKE LOWER(CONCAT('%', :search, '%')))
                ORDER BY b.createdAt DESC
            """)
    Page<Billing> searchBillingsByStatus(Long hospitalId, String search, java.util.Collection<String> statuses, Pageable pageable);

    java.util.Optional<Billing> findTopByPatientIdOrderByCreatedAtDesc(Long patientId);

    @Query("""
        SELECT b FROM Billing b
        WHERE b.id IN (
            SELECT MAX(b2.id)
            FROM Billing b2
            WHERE b2.patientId IN :patientIds
            GROUP BY b2.patientId
        )
    """)
    List<Billing> findLatestBillForPatients(@org.springframework.data.repository.query.Param("patientIds") List<Long> patientIds);

    List<Billing> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    /** Patient File: every bill of one patient at this hospital, newest first. */
    List<Billing> findByPatientIdAndHospitalIdOrderByCreatedAtDesc(Long patientId, Long hospitalId);

    java.util.List<Billing> findByIpdAdmissionId(Long ipdAdmissionId);

    boolean existsByAppointmentId(Long appointmentId);

    boolean existsByOpdId(Long opdId);

    java.util.Optional<Billing> findByAppointmentId(Long appointmentId);


    /** Every bill raised against one OPD visit, tenant-scoped (e.g. the visit that led to an admission). */
    java.util.List<Billing> findByOpdIdAndHospitalId(Long opdId, Long hospitalId);

    /** The bills for one page of OPD visits (tenant-scoped), to show payment status on the OPD list. */
    java.util.List<Billing> findByHospitalIdAndOpdIdIn(Long hospitalId, java.util.Collection<Long> opdIds);

    java.util.Optional<Billing> findFirstByAppointmentIdOrderByIdDesc(Long appointmentId);

    /**
     * The OPD visit's own bill. An admission raised from the visit also carries its {@code opd_id},
     * so "the bill with this opd_id" is ambiguous; the visit's bill is the one with no admission.
     */
    java.util.Optional<Billing> findFirstByOpdIdAndIpdAdmissionIdIsNullOrderByIdDesc(Long opdId);

    java.util.List<Billing> findByHospitalIdAndCreatedAtAfter(Long hospitalId, java.time.LocalDateTime createdAt);
}
