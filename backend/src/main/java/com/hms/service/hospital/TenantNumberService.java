package com.hms.service.hospital;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Per-facility record numbers for OPD cases and staff (audit 1.8/1.9): OPD-1, DOC1, REC1 …
 * counted inside each facility. Patient and bill numbers are {@link TenantCustomIdAllocator}'s.
 *
 * <p>Same table and rules as that allocator ({@code tenant_number_sequences}, V51): each number
 * comes from the facility's counter row, read and advanced under the facility row lock, so two
 * desks at once get consecutive numbers. The first time a facility asks for a kind, its counter
 * starts after the highest such number it already has: existing records keep their numbers and
 * nothing is ever reissued.
 */
@Component
public class TenantNumberService {

    /** The kinds of number, their prefix and where the facility's existing ones live. */
    public enum Kind {
        OPD("OPD-", "SELECT case_id FROM opd WHERE hospital_id = :h AND case_id LIKE 'OPD-%'"),
        DOCTOR("DOC", "SELECT custom_id FROM doctors WHERE hospital_id = :h AND custom_id LIKE 'DOC%'"),
        RECEPTIONIST("REC", "SELECT custom_id FROM users WHERE hospital_id = :h AND custom_id LIKE 'REC%'"),
        NURSE("NRS", "SELECT custom_id FROM users WHERE hospital_id = :h AND custom_id LIKE 'NRS%'"),
        PHARMACIST("PHA", "SELECT custom_id FROM users WHERE hospital_id = :h AND custom_id LIKE 'PHA%'"),
        OT_INCHARGE("OTI", "SELECT custom_id FROM users WHERE hospital_id = :h AND custom_id LIKE 'OTI%'");

        final String prefix;
        final String existing;

        Kind(String prefix, String existing) {
            this.prefix = prefix;
            this.existing = existing;
        }

        public String prefix() {
            return prefix;
        }
    }

    @PersistenceContext
    private EntityManager entityManager;

    private final TenantCustomIdAllocator tenantLock;

    public TenantNumberService(TenantCustomIdAllocator tenantLock) {
        this.tenantLock = tenantLock;
    }

    /** The next number of this kind for the facility, e.g. "PAT14". Must run inside the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String next(Long hospitalId, Kind kind) {
        return kind.prefix + nextValue(hospitalId, kind);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long nextValue(Long hospitalId, Kind kind) {
        tenantLock.lockTenant(hospitalId);
        List<?> rows = entityManager.createNativeQuery(
                        "SELECT next_value FROM tenant_number_sequences WHERE hospital_id = :h AND kind = :n FOR UPDATE")
                .setParameter("h", hospitalId).setParameter("n", kind.name()).getResultList();
        long value;
        if (rows.isEmpty()) {
            value = highestExisting(hospitalId, kind) + 1;
            entityManager.createNativeQuery(
                            "INSERT INTO tenant_number_sequences (hospital_id, kind, next_value, updated_at)"
                                    + " VALUES (:h, :n, :v, CURRENT_TIMESTAMP)")
                    .setParameter("h", hospitalId).setParameter("n", kind.name()).setParameter("v", value + 1)
                    .executeUpdate();
        } else {
            value = ((Number) rows.get(0)).longValue();
            entityManager.createNativeQuery(
                            "UPDATE tenant_number_sequences SET next_value = :v, updated_at = CURRENT_TIMESTAMP"
                                    + " WHERE hospital_id = :h AND kind = :n")
                    .setParameter("v", value + 1).setParameter("h", hospitalId).setParameter("n", kind.name())
                    .executeUpdate();
        }
        return value;
    }

    /** The largest number of this kind the facility already uses (0 when none). */
    long highestExisting(Long hospitalId, Kind kind) {
        long max = 0;
        for (Object v : entityManager.createNativeQuery(kind.existing).setParameter("h", hospitalId).getResultList()) {
            max = Math.max(max, parse(String.valueOf(v), kind.prefix));
        }
        return max;
    }

    /** "PAT12" → 12; anything that is not prefix + digits counts as 0. */
    static long parse(String value, String prefix) {
        if (value == null || !value.startsWith(prefix)) return 0;
        String digits = value.substring(prefix.length());
        if (digits.isEmpty() || digits.length() > 18 || !digits.chars().allMatch(Character::isDigit)) return 0;
        return Long.parseLong(digits);
    }
}
