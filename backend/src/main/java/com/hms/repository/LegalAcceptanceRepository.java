package com.hms.repository;

import com.hms.entity.LegalAcceptance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

/** Append-only acceptance evidence. There is deliberately no delete or update method here. */
public interface LegalAcceptanceRepository extends JpaRepository<LegalAcceptance, Long> {

    @Query("SELECT a.documentId FROM LegalAcceptance a WHERE a.userId = :userId AND a.documentId IN :documentIds")
    List<Long> acceptedByUser(Long userId, Collection<Long> documentIds);

    @Query("SELECT DISTINCT a.documentId FROM LegalAcceptance a "
            + "WHERE a.hospitalId = :hospitalId AND a.onBehalfOfFacility = true AND a.documentId IN :documentIds")
    List<Long> acceptedForFacility(Long hospitalId, Collection<Long> documentIds);

    Page<LegalAcceptance> findByHospitalIdOrderByAcceptedAtDesc(Long hospitalId, Pageable pageable);

    @Query("SELECT a FROM LegalAcceptance a WHERE a.onBehalfOfFacility = true "
            + "AND a.hospitalId IN :hospitalIds AND a.documentId IN :documentIds")
    List<LegalAcceptance> facilityAcceptances(Collection<Long> hospitalIds, Collection<Long> documentIds);
}
