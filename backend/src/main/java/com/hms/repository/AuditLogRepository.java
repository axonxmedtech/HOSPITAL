package com.hms.repository;

import com.hms.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    // Find logs ordered by timestamp descending (newest first)
    List<AuditLog> findAllByOrderByTimestampDesc();

    // Platform-level actions only: hospitalId is null for Super Admin / platform actions
    // (tenant onboarding, plan changes, password resets), non-null for a tenant's own events.
    List<AuditLog> findByHospitalIdIsNullOrderByTimestampDesc();

    List<AuditLog> findByHospitalIdOrderByTimestampDesc(Long hospitalId);

    List<AuditLog> findByHospitalIdAndActionContainingIgnoreCaseOrderByTimestampDesc(Long hospitalId, String action);

    List<AuditLog> findByEntityTypeAndEntityIdOrderByTimestampDesc(String entityType, String entityId);

    List<AuditLog> findByActionOrderByTimestampDesc(String action);

    List<AuditLog> findByEntityTypeAndActionOrderByTimestampDesc(String entityType, String action);

    List<AuditLog> findByHospitalIdAndPerformedByRoleOrderByTimestampDesc(Long hospitalId, String performedByRole);

    List<AuditLog> findByHospitalIdAndPerformedByRoleAndActionContainingIgnoreCaseOrderByTimestampDesc(Long hospitalId, String performedByRole, String action);

    List<AuditLog> findByEntityTypeAndEntityIdAndHospitalIdOrderByTimestampDesc(String entityType, String entityId, Long hospitalId);

    List<AuditLog> findByEntityTypeAndHospitalIdAndActionAndEntityIdInOrderByTimestampAsc(String entityType, Long hospitalId, String action, List<String> entityIds);

    // Pharmacy audit logs: only SUPPLIER, MEDICINE_BATCH, PURCHASE_INVOICE, PHARMACY_SALE
    @org.springframework.data.jpa.repository.Query(
        "SELECT a FROM AuditLog a WHERE a.hospitalId = :hid " +
        "AND a.entityType IN ('SUPPLIER', 'MEDICINE_BATCH', 'PURCHASE_INVOICE', 'PHARMACY_SALE') " +
        "AND (:branchId IS NULL OR a.branchId IS NULL OR a.branchId = :branchId) " +
        "AND (:role IS NULL OR a.performedByRole = :role) " +
        "AND (:search IS NULL OR LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%'))) " +
        "ORDER BY a.timestamp DESC")
    List<AuditLog> findPharmacyLogs(
        @org.springframework.data.repository.query.Param("hid") Long hospitalId,
        @org.springframework.data.repository.query.Param("branchId") Long branchId,
        @org.springframework.data.repository.query.Param("role") String role,
        @org.springframework.data.repository.query.Param("search") String search,
        org.springframework.data.domain.Pageable limit);

    // Limited reads for the audit screens: newest first, at most the page asked for. The
    // unlimited versions above loaded a tenant's entire audit history on every open.
    List<AuditLog> findByHospitalIdOrderByTimestampDesc(Long hospitalId, org.springframework.data.domain.Pageable limit);
    List<AuditLog> findByHospitalIdAndActionContainingIgnoreCaseOrderByTimestampDesc(Long hospitalId, String action, org.springframework.data.domain.Pageable limit);
    List<AuditLog> findByHospitalIdAndPerformedByRoleOrderByTimestampDesc(Long hospitalId, String performedByRole, org.springframework.data.domain.Pageable limit);
    List<AuditLog> findByHospitalIdAndPerformedByRoleAndActionContainingIgnoreCaseOrderByTimestampDesc(Long hospitalId, String performedByRole, String action, org.springframework.data.domain.Pageable limit);
    List<AuditLog> findByHospitalIdIsNullOrderByTimestampDesc(org.springframework.data.domain.Pageable limit);

    // ── Paged audit browsing (any period, in full): filters run in the database ─────────────
    // from inclusive, to exclusive; any filter may be null. Order comes from the Pageable.

    @org.springframework.data.jpa.repository.Query("SELECT a FROM AuditLog a WHERE a.hospitalId = :hid "
            + "AND (:role IS NULL OR a.performedByRole = :role) "
            + "AND (:search IS NULL OR LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%'))) "
            + "AND (:fromTs IS NULL OR a.timestamp >= :fromTs) AND (:toTs IS NULL OR a.timestamp < :toTs)")
    org.springframework.data.domain.Page<AuditLog> pageHospitalLogs(@org.springframework.data.repository.query.Param("hid") Long hospitalId,
            @org.springframework.data.repository.query.Param("role") String role, @org.springframework.data.repository.query.Param("search") String search,
            @org.springframework.data.repository.query.Param("fromTs") java.time.LocalDateTime from, @org.springframework.data.repository.query.Param("toTs") java.time.LocalDateTime to,
            org.springframework.data.domain.Pageable page);

    @org.springframework.data.jpa.repository.Query("SELECT a FROM AuditLog a WHERE a.hospitalId = :hid "
            + "AND a.entityType IN ('SUPPLIER', 'MEDICINE_BATCH', 'PURCHASE_INVOICE', 'PHARMACY_SALE') "
            + "AND (:branchId IS NULL OR a.branchId IS NULL OR a.branchId = :branchId) "
            + "AND (:role IS NULL OR a.performedByRole = :role) "
            + "AND (:search IS NULL OR LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%'))) "
            + "AND (:fromTs IS NULL OR a.timestamp >= :fromTs) AND (:toTs IS NULL OR a.timestamp < :toTs)")
    org.springframework.data.domain.Page<AuditLog> pagePharmacyLogs(@org.springframework.data.repository.query.Param("hid") Long hospitalId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId, @org.springframework.data.repository.query.Param("role") String role, @org.springframework.data.repository.query.Param("search") String search,
            @org.springframework.data.repository.query.Param("fromTs") java.time.LocalDateTime from, @org.springframework.data.repository.query.Param("toTs") java.time.LocalDateTime to,
            org.springframework.data.domain.Pageable page);

    /** Platform-level activity (Super Admin actions carry no hospital). action: exact match. */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM AuditLog a WHERE a.hospitalId IS NULL "
            + "AND (:action IS NULL OR a.action = :action) "
            + "AND (:fromTs IS NULL OR a.timestamp >= :fromTs) AND (:toTs IS NULL OR a.timestamp < :toTs)")
    org.springframework.data.domain.Page<AuditLog> pagePlatformLogs(@org.springframework.data.repository.query.Param("action") String action,
            @org.springframework.data.repository.query.Param("fromTs") java.time.LocalDateTime from, @org.springframework.data.repository.query.Param("toTs") java.time.LocalDateTime to,
            org.springframework.data.domain.Pageable page);

    /** The distinct platform actions, for the action filter of the paged platform view. */
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT a.action FROM AuditLog a WHERE a.hospitalId IS NULL ORDER BY a.action")
    List<String> platformActions();
}
