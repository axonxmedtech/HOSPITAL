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

    @Query("SELECT i FROM SecurityIncident i WHERE i.hospitalId IS NULL AND i.status IN :statuses ORDER BY i.detectedAt DESC")
    Page<SecurityIncident> platformIncidents(Collection<String> statuses, Pageable pageable);

    @Query("SELECT i FROM SecurityIncident i WHERE i.hospitalId = :hospitalId AND i.status IN :statuses ORDER BY i.detectedAt DESC")
    Page<SecurityIncident> facilityIncidents(Long hospitalId, Collection<String> statuses, Pageable pageable);
}
