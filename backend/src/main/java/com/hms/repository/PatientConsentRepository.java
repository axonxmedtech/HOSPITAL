package com.hms.repository;

import com.hms.entity.PatientConsent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Append-only consent history. There is deliberately no delete or update method here. */
public interface PatientConsentRepository extends JpaRepository<PatientConsent, Long> {

    Optional<PatientConsent> findFirstByHospitalIdAndPatientIdOrderByIdDesc(Long hospitalId, Long patientId);

    List<PatientConsent> findByHospitalIdAndPatientIdOrderByIdDesc(Long hospitalId, Long patientId);

    /** Latest consent row per patient, for a batch of patients (list badges). */
    @Query("SELECT c FROM PatientConsent c WHERE c.hospitalId = :hospitalId AND c.patientId IN :patientIds "
            + "AND c.id = (SELECT MAX(c2.id) FROM PatientConsent c2 WHERE c2.hospitalId = :hospitalId "
            + "AND c2.patientId = c.patientId)")
    List<PatientConsent> latestFor(Long hospitalId, Collection<Long> patientIds);
}
