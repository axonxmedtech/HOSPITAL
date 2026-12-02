package com.hms.repository;

import com.hms.entity.IncidentFacilityNotice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IncidentFacilityNoticeRepository extends JpaRepository<IncidentFacilityNotice, Long> {
    List<IncidentFacilityNotice> findByIncidentIdOrderByIdAsc(Long incidentId);

    Optional<IncidentFacilityNotice> findByIncidentIdAndHospitalId(Long incidentId, Long hospitalId);

    Optional<IncidentFacilityNotice> findByIdAndHospitalId(Long id, Long hospitalId);

    Page<IncidentFacilityNotice> findByHospitalIdOrderByIdDesc(Long hospitalId, Pageable pageable);

    long countByHospitalIdAndAcknowledgedAtIsNull(Long hospitalId);

    List<IncidentFacilityNotice> findByAcknowledgedAtIsNullAndNotifiedAtBefore(java.time.LocalDateTime before);
}
