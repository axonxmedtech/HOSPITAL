package com.hms.repository;

import com.hms.entity.PrivacyRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Privacy requests are never deleted (no delete method on purpose). */
public interface PrivacyRequestRepository extends JpaRepository<PrivacyRequest, Long> {

    Optional<PrivacyRequest> findByIdAndHospitalId(Long id, Long hospitalId);

    List<PrivacyRequest> findByHospitalIdAndPatientIdOrderByIdDesc(Long hospitalId, Long patientId);

    @Query("SELECT r FROM PrivacyRequest r WHERE r.hospitalId = :hospitalId "
            + "AND r.status IN :statuses AND (:type IS NULL OR r.type = :type) "
            + "AND (:dueBefore IS NULL OR r.dueAt < :dueBefore) "
            + "ORDER BY r.dueAt ASC, r.id ASC")
    Page<PrivacyRequest> search(Long hospitalId, Collection<String> statuses, String type,
                                LocalDateTime dueBefore, Pageable pageable);

    long countByHospitalIdAndStatusIn(Long hospitalId, Collection<String> statuses);

    long countByHospitalIdAndStatusInAndDueAtBefore(Long hospitalId, Collection<String> statuses, LocalDateTime dueBefore);

    /** Every facility's active requests due before the given time (the deadline alert job). */
    List<PrivacyRequest> findByStatusInAndDueAtBefore(Collection<String> statuses, LocalDateTime dueBefore);

    Optional<PrivacyRequest> findFirstByHospitalIdAndPatientIdAndTypeAndStatusOrderByClosedAtDesc(
            Long hospitalId, Long patientId, String type, String status);
}
