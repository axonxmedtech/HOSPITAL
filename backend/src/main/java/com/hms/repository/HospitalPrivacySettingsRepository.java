package com.hms.repository;

import com.hms.entity.HospitalPrivacySettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface HospitalPrivacySettingsRepository extends JpaRepository<HospitalPrivacySettings, Long> {
    Optional<HospitalPrivacySettings> findByHospitalId(Long hospitalId);
}
