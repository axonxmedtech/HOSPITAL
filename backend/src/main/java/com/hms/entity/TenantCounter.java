package com.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;

/**
 * The next number a facility hands out for one kind of record (patients PAT, OPD cases OPD,
 * doctors DOC, receptionists REC, nurses NRS, pharmacists PHA, OT in-charges OTI). Numbers run
 * per facility, so a new clinic's first patient is PAT1 rather than whatever the platform-wide
 * row id happened to be. Read and advanced only under the facility lock
 * ({@code TenantCustomIdAllocator.lockTenant}).
 */
@Entity
@Table(name = "tenant_counters", uniqueConstraints = {
        @UniqueConstraint(name = "uk_tenant_counter", columnNames = {"hospital_id", "counter_name"})})
@Data
public class TenantCounter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    @Column(name = "counter_name", nullable = false, length = 20)
    private String counterName;

    @Column(name = "next_value", nullable = false)
    private Long nextValue;
}
