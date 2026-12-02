package com.hms.service.hospital.privacy;

import com.hms.entity.Hospital;
import com.hms.entity.HospitalPrivacySettings;
import com.hms.entity.PatientPrivacyNotice;
import com.hms.repository.HospitalPrivacySettingsRepository;
import com.hms.repository.HospitalRepository;
import com.hms.repository.PatientPrivacyNoticeRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PatientNoticeServiceTest {

    @Mock PatientPrivacyNoticeRepository notices;
    @Mock HospitalPrivacySettingsRepository settings;
    @Mock HospitalRepository hospitals;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;

    PatientNoticeService service;
    static final Long HOSPITAL = 4L;

    @BeforeEach
    void setUp() {
        service = new PatientNoticeService(notices, settings, hospitals, securityHelper, auditLogService);
        when(securityHelper.getCurrentHospitalId()).thenReturn(HOSPITAL);
        when(securityHelper.getCurrentUserEmail()).thenReturn("admin@h.test");
        when(notices.save(any())).thenAnswer(i -> i.getArgument(0));
        Hospital h = new Hospital();
        h.setName("Sunrise Hospital");
        h.setAddress("MG Road, Pune");
        when(hospitals.lockById(HOSPITAL)).thenReturn(Optional.of(h));
    }

    @Test
    void firstUse_publishesTheStandardNoticeFilledWithFacilityDetails_inThreeLanguages() {
        HospitalPrivacySettings s = new HospitalPrivacySettings();
        s.setGrievanceOfficerName("Dr Meera Joshi");
        s.setGrievanceOfficerPhone("9800000000");
        when(settings.findByHospitalId(HOSPITAL)).thenReturn(Optional.of(s));
        when(notices.findFirstByHospitalIdAndStatus(HOSPITAL, "PUBLISHED")).thenReturn(Optional.empty());
        when(notices.maxVersion(HOSPITAL)).thenReturn(0);

        PatientPrivacyNotice n = service.current();

        assertThat(n.getStatus()).isEqualTo("PUBLISHED");
        assertThat(n.getVersion()).isEqualTo(1);
        assertThat(n.getContentHash()).hasSize(64);
        assertThat(n.getContentEn()).contains("Sunrise Hospital", "MG Road, Pune", "Dr Meera Joshi, 9800000000")
                .doesNotContain("{{");
        assertThat(n.getContentHi()).contains("Sunrise Hospital", "शिकायत अधिकारी").doesNotContain("{{");
        assertThat(n.getContentMr()).contains("Sunrise Hospital", "तक्रार अधिकाऱ्याशी").doesNotContain("{{");
    }

    @Test
    void withoutAGrievanceOfficer_theNoticeNamesTheAdministrator() {
        when(settings.findByHospitalId(HOSPITAL)).thenReturn(Optional.empty());
        when(notices.findFirstByHospitalIdAndStatus(HOSPITAL, "PUBLISHED")).thenReturn(Optional.empty());
        assertThat(service.current().getContentEn()).contains("hospital administrator");
    }

    @Test
    void publishedNoticeIsFrozen() {
        when(notices.findByIdAndHospitalIdAndStatus(9L, HOSPITAL, "DRAFT")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateDraft(9L, "x", null, null, null)).hasMessageContaining("frozen");
    }

    @Test
    void publishingADraft_retiresThePreviousVersion() {
        PatientPrivacyNotice old = new PatientPrivacyNotice();
        old.setStatus("PUBLISHED");
        PatientPrivacyNotice d = new PatientPrivacyNotice();
        d.setId(5L);
        d.setHospitalId(HOSPITAL);
        d.setVersion(2);
        d.setContentEn("new text");
        d.setStatus("DRAFT");
        when(notices.findByIdAndHospitalIdAndStatus(5L, HOSPITAL, "DRAFT")).thenReturn(Optional.of(d));
        when(notices.findFirstByHospitalIdAndStatus(HOSPITAL, "PUBLISHED")).thenReturn(Optional.of(old));

        PatientPrivacyNotice out = service.publish(5L);

        assertThat(out.getStatus()).isEqualTo("PUBLISHED");
        assertThat(out.getContentHash()).isEqualTo(PatientNoticeService.hash(d));
        assertThat(old.getStatus()).isEqualTo("RETIRED");
    }

    @Test
    void grievanceOfficer_needsNameAndAContact() {
        assertThatThrownBy(() -> service.updateSettings("Meera", null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updateSettings("Meera", "not-an-email", null)).hasMessageContaining("valid email");
    }

    @Test
    void textFallsBackToEnglishWhenALanguageIsEmpty() {
        PatientPrivacyNotice n = new PatientPrivacyNotice();
        n.setContentEn("english");
        n.setContentHi("hindi");
        assertThat(PatientNoticeService.text(n, "HI")).isEqualTo("hindi");
        assertThat(PatientNoticeService.text(n, "MR")).isEqualTo("english");
    }
}
