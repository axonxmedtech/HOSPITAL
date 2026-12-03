package com.hms.repository;

import com.hms.entity.SecurityIncidentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Append-only incident history. */
public interface SecurityIncidentEventRepository extends JpaRepository<SecurityIncidentEvent, Long> {
    List<SecurityIncidentEvent> findByIncidentIdOrderByIdAsc(Long incidentId);
}
