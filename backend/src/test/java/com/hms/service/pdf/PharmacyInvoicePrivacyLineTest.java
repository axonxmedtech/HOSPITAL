package com.hms.service.pdf;

import com.hms.entity.Hospital;
import com.hms.entity.HospitalPrivacySettings;
import com.hms.repository.HospitalPrivacySettingsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** DPDP notice printed on a pharmacy tax invoice: names the grievance officer, or the counter. */
class PharmacyInvoicePrivacyLineTest {

    private BillingPdfService service(HospitalPrivacySettingsRepository repo) {
        BillingPdfService s = new BillingPdfService();
        ReflectionTestUtils.setField(s, "privacySettingsRepository", repo);
        return s;
    }

    private static Hospital hospital() {
        Hospital h = new Hospital();
        h.setId(3L);
        return h;
    }

    @Test
    void namesTheGrievanceOfficerWhenSet() {
        HospitalPrivacySettingsRepository repo = mock(HospitalPrivacySettingsRepository.class);
        HospitalPrivacySettings s = new HospitalPrivacySettings();
        s.setGrievanceOfficerName("Meera Joshi");
        s.setGrievanceOfficerPhone("9800000000");
        when(repo.findByHospitalId(3L)).thenReturn(Optional.of(s));
        assertThat(service(repo).customerPrivacyLine(hospital()))
                .startsWith("Privacy:").contains("Meera Joshi, 9800000000");
    }

    @Test
    void fallsBackToTheCounter_andNeverBreaksTheBill() {
        HospitalPrivacySettingsRepository repo = mock(HospitalPrivacySettingsRepository.class);
        when(repo.findByHospitalId(anyLong())).thenReturn(Optional.empty());
        assertThat(service(repo).customerPrivacyLine(hospital())).contains("pharmacist at the counter");

        when(repo.findByHospitalId(anyLong())).thenThrow(new RuntimeException("db down"));
        assertThat(service(repo).customerPrivacyLine(hospital())).contains("pharmacist at the counter");
    }
}
