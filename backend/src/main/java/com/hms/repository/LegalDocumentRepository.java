package com.hms.repository;

import com.hms.entity.LegalDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** Platform-wide legal documents (no hospital_id): the same contract applies to every client. */
public interface LegalDocumentRepository extends JpaRepository<LegalDocument, Long> {

    List<LegalDocument> findByStatus(String status);

    Optional<LegalDocument> findByIdAndStatus(Long id, String status);

    Optional<LegalDocument> findFirstByDocTypeAndStatus(String docType, String status);

    List<LegalDocument> findAllByOrderByDocTypeAscVersionDesc();

    @Query("SELECT COALESCE(MAX(d.version), 0) FROM LegalDocument d WHERE d.docType = :docType")
    int maxVersion(String docType);
}
