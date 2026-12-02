package com.hms.service.hospital;

import com.hms.entity.Hospital;
import com.hms.entity.Patient;
import com.hms.repository.HospitalRepository;
import com.hms.repository.PatientRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Audit 1.8/1.9: record numbers run per facility. A new clinic's first patient is PAT1 (it was
 * PAT7, the platform-wide row id), and a facility that already has numbers carries on after its
 * highest one, so nothing is reissued.
 */
@SpringBootTest
@ActiveProfiles("test")
class TenantNumberServiceTest {

    @Autowired TenantNumberService numbers;
    @Autowired HospitalRepository hospitalRepository;
    @Autowired PatientRepository patientRepository;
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
        assertThat(next(a, TenantNumberService.Kind.PATIENT)).isEqualTo("PAT1");
        assertThat(next(a, TenantNumberService.Kind.PATIENT)).isEqualTo("PAT2");
        assertThat(next(b, TenantNumberService.Kind.PATIENT)).isEqualTo("PAT1");
        assertThat(next(b, TenantNumberService.Kind.OPD)).isEqualTo("OPD-1");
        assertThat(next(a, TenantNumberService.Kind.DOCTOR)).isEqualTo("DOC1");
        assertThat(next(a, TenantNumberService.Kind.PHARMACIST)).isEqualTo("PHA1");
    }

    @Test
    void aFacilityWithNumbersAlreadyCarriesOnAfterItsHighest() {
        Long c = newHospital();
        Patient p = new Patient();
        p.setName("Existing");
        p.setHospitalId(c);
        p.setPublicId("pn-" + System.nanoTime());
        p.setGender("MALE");
        p.setPhone("9900000009");
        p.setIsActive(true);
        p.setDateOfBirth(LocalDate.of(1990, 1, 1));
        p.setCustomId("PAT40");
        patientRepository.save(p);

        assertThat(next(c, TenantNumberService.Kind.PATIENT)).isEqualTo("PAT41");
        assertThat(next(c, TenantNumberService.Kind.PATIENT)).isEqualTo("PAT42");
    }

    @Test
    void onlyPrefixPlusDigitsCounts() {
        assertThat(TenantNumberService.parse("PAT12", "PAT")).isEqualTo(12);
        assertThat(TenantNumberService.parse("PAT-ABC", "PAT")).isZero();
        assertThat(TenantNumberService.parse("OPD-7", "OPD-")).isEqualTo(7);
        assertThat(TenantNumberService.parse(null, "PAT")).isZero();
    }
}
