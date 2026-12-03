package com.hms.repository;

import com.hms.entity.SecurityIncident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.Optional;

/** Incidents are never deleted (no delete method on purpose). */
public interface SecurityIncidentRepository extends JpaRepository<SecurityIncident, Long> {

    @Query("SELECT i FROM SecurityIncident i WHERE i.id = :id AND i.hospitalId IS NULL")
    Optional<SecurityIncident> findPlatformIncident(Long id);

    Optional<SecurityIncident> findByIdAndHospitalId(Long id, Long hospitalId);

    /** Facilities' own personal-data incidents not yet reported to the Board, detected before the time. */
    @Query("SELECT i FROM SecurityIncident i WHERE i.hospitalId IS NOT NULL AND i.personalDataAffected = true "
            + "AND i.boardReportedAt IS NULL AND i.status <> 'CLOSED' AND i.detectedAt < :detectedBefore")
    java.util.List<SecurityIncident> facilityIncidentsAwaitingBoard(java.time.LocalDateTime detectedBefore);

    /** AxonX's own active incidents (for the platform attention banner). */
    @Query("SELECT i FROM SecurityIncident i WHERE i.hospitalId IS NULL AND i.status <> 'CLOSED'")
    java.util.List<SecurityIncident> activePlatformIncidents();

    @Query("SELECT i FROM SecurityIncident i WHERE i.hospitalId IS NULL AND i.status IN :statuses ORDER BY i.detectedAt DESC")
    Page<SecurityIncident> platformIncidents(Collection<String> statuses, Pageable pageable);

    @Query("SELECT i FROM SecurityIncident i WHERE i.hospitalId = :hospitalId AND i.status IN :statuses ORDER BY i.detectedAt DESC")
    Page<SecurityIncident> facilityIncidents(Long hospitalId, Collection<String> statuses, Pageable pageable);
}
