package com.hms.repository;

import com.hms.entity.PrivacyRequestEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Append-only history of privacy requests. */
public interface PrivacyRequestEventRepository extends JpaRepository<PrivacyRequestEvent, Long> {
    List<PrivacyRequestEvent> findByHospitalIdAndRequestIdOrderByIdAsc(Long hospitalId, Long requestId);
}
