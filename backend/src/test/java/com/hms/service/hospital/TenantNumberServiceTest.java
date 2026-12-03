package com.hms.service.hospital;

import com.hms.entity.Hospital;
import com.hms.repository.HospitalRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Audit 1.8/1.9: OPD and staff numbers run per facility, in the same tenant_number_sequences table
 * as patient / bill numbers. A new clinic's first visit is OPD-1 and first doctor DOC1, and a
 * facility that already has numbers carries on after its highest one, so nothing is reissued.
 */
@SpringBootTest
@ActiveProfiles("test")
class TenantNumberServiceTest {

    @Autowired TenantNumberService numbers;
    @Autowired HospitalRepository hospitalRepository;
    @Autowired com.hms.repository.DoctorRepository doctorRepository;
    @Autowired TransactionTemplate tx;

    private Long newHospital() {
        Hospital h = new Hospital();
        h.setName("Numbering facility");
        h.setCustomId("HID-" + System.nanoTime());
        h.setSubscriptionStatus("ACTIVE");
        h.setIsActive(true);
        h.setModules(List.of("OPD"));
        h.setIsSingleDoctor(false);
        return hospitalRepository.save(h).getId();
    }

    private String next(Long hospitalId, TenantNumberService.Kind kind) {
        return tx.execute(s -> numbers.next(hospitalId, kind));
    }

    @Test
    void everyFacilityCountsFromOne_independently() {
        Long a = newHospital();
        Long b = newHospital();
        assertThat(next(a, TenantNumberService.Kind.OPD)).isEqualTo("OPD-1");
        assertThat(next(a, TenantNumberService.Kind.OPD)).isEqualTo("OPD-2");
        assertThat(next(b, TenantNumberService.Kind.OPD)).isEqualTo("OPD-1");
        assertThat(next(a, TenantNumberService.Kind.DOCTOR)).isEqualTo("DOC1");
        assertThat(next(a, TenantNumberService.Kind.PHARMACIST)).isEqualTo("PHA1");
    }

    @Test
    void aFacilityWithNumbersAlreadyCarriesOnAfterItsHighest() {
        Long c = newHospital();
        com.hms.entity.Doctor d = new com.hms.entity.Doctor();
        d.setName("Existing");
        d.setHospitalId(c);
        d.setIsActive(true);
        d.setEmail("existing-" + System.nanoTime() + "@numbers.test");
        d.setPublicId("dn-" + System.nanoTime());
        d.setPhone("9800000009");
        d.setSpecialization("GP");
        d.setCustomId("DOC40");
        doctorRepository.save(d);

        assertThat(next(c, TenantNumberService.Kind.DOCTOR)).isEqualTo("DOC41");
        assertThat(next(c, TenantNumberService.Kind.DOCTOR)).isEqualTo("DOC42");
    }

    @Test
    void onlyPrefixPlusDigitsCounts() {
        assertThat(TenantNumberService.parse("PAT12", "PAT")).isEqualTo(12);
        assertThat(TenantNumberService.parse("PAT-ABC", "PAT")).isZero();
        assertThat(TenantNumberService.parse("OPD-7", "OPD-")).isEqualTo(7);
        assertThat(TenantNumberService.parse(null, "PAT")).isZero();
    }
}
