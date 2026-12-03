package com.hms.repository;

import com.hms.entity.PatientPrivacyNotice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PatientPrivacyNoticeRepository extends JpaRepository<PatientPrivacyNotice, Long> {

    Optional<PatientPrivacyNotice> findFirstByHospitalIdAndStatus(Long hospitalId, String status);

    Optional<PatientPrivacyNotice> findByIdAndHospitalIdAndStatus(Long id, Long hospitalId, String status);

    Optional<PatientPrivacyNotice> findByIdAndHospitalId(Long id, Long hospitalId);

    List<PatientPrivacyNotice> findByHospitalIdOrderByVersionDesc(Long hospitalId);

    @Query("SELECT COALESCE(MAX(n.version), 0) FROM PatientPrivacyNotice n WHERE n.hospitalId = :hospitalId")
    int maxVersion(Long hospitalId);
}
