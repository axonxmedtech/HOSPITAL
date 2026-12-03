package com.hms.service.hospital.privacy;

import com.hms.entity.Patient;
import com.hms.entity.PatientConsent;
import com.hms.entity.PatientPrivacyNotice;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.PatientConsentRepository;
import com.hms.repository.PatientRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PatientConsentServiceTest {

    @Mock PatientConsentRepository consents;
    @Mock PatientRepository patients;
    @Mock PatientNoticeService noticeService;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;

    PatientConsentService service;
    Patient adult;
    Patient child;
    PatientPrivacyNotice notice;

    static final Long HOSPITAL = 3L;

    @BeforeEach
    void setUp() {
        service = new PatientConsentService(consents, patients, noticeService, securityHelper, auditLogService);
        when(securityHelper.getCurrentHospitalId()).thenReturn(HOSPITAL);
        when(securityHelper.getCurrentUserEmail()).thenReturn("desk@h.test");
        when(securityHelper.getCurrentUserRole()).thenReturn("RECEPTIONIST");
        adult = patient(10L, "PAT-A", LocalDate.now().minusYears(40));
        child = patient(11L, "PAT-C", LocalDate.now().minusYears(9));
        notice = new PatientPrivacyNotice();
        notice.setId(77L);
        notice.setVersion(2);
        notice.setContentHash("h2");
        when(noticeService.currentFor(HOSPITAL)).thenReturn(notice);
        when(consents.save(any())).thenAnswer(i -> i.getArgument(0));
        when(patients.findByPublicIdAndHospitalId("PAT-A", HOSPITAL)).thenReturn(Optional.of(adult));
        when(patients.findByPublicIdAndHospitalId("PAT-C", HOSPITAL)).thenReturn(Optional.of(child));
    }

    static Patient patient(Long id, String publicId, LocalDate dob) {
        Patient p = new Patient();
        p.setId(id);
        p.setPublicId(publicId);
        p.setHospitalId(HOSPITAL);
        p.setDateOfBirth(dob);
        return p;
    }

    static ConsentChoice given(String by, String gName, String gRel) {
        return new ConsentChoice("GIVEN", by, gName, gRel, "VERBAL", "HI", null);
    }

    @Test
    void registrationWithoutAChoice_isRefused() {
        assertThatThrownBy(() -> service.validateForRegistration(null, adult.getDateOfBirth()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Emergency");
    }

    @Test
    void emergencyRegistration_isAllowed_asPending() {
        ConsentChoice c = service.validateForRegistration(new ConsentChoice("pending", null, null, null, null, null, null),
                child.getDateOfBirth());
        assertThat(c.status()).isEqualTo("PENDING");
        assertThat(c.note()).isEqualTo("EMERGENCY");
    }

    @Test
    void aChild_needsAGuardianWithNameAndRelation() {
        assertThatThrownBy(() -> service.validateForRegistration(given("PATIENT", null, null), child.getDateOfBirth()))
                .hasMessageContaining("under 18");
        assertThatThrownBy(() -> service.validateForRegistration(given("GUARDIAN", "R", null), child.getDateOfBirth()))
                .isInstanceOf(IllegalArgumentException.class);
        ConsentChoice ok = service.validateForRegistration(given("guardian", " Ravi Kumar ", "Father"), child.getDateOfBirth());
        assertThat(ok.guardianName()).isEqualTo("Ravi Kumar");
    }

    @Test
    void consentGiven_pointsAtTheCurrentNoticeVersionAndHash() {
        ConsentChoice c = service.validateForRegistration(given("PATIENT", null, null), adult.getDateOfBirth());
        service.recordAtRegistration(adult, c);

        ArgumentCaptor<PatientConsent> saved = ArgumentCaptor.forClass(PatientConsent.class);
        verify(consents).save(saved.capture());
        PatientConsent row = saved.getValue();
        assertThat(row.getStatus()).isEqualTo("GIVEN");
        assertThat(row.getNoticeId()).isEqualTo(77L);
        assertThat(row.getNoticeVersion()).isEqualTo(2);
        assertThat(row.getContentHash()).isEqualTo("h2");
        assertThat(row.getLanguage()).isEqualTo("HI");
        assertThat(row.getRecordedBy()).isEqualTo("desk@h.test");
        assertThat(row.getHospitalId()).isEqualTo(HOSPITAL);
    }

    @Test
    void bookingCreatesAPendingRow_withoutTouchingTheNotice() {
        service.recordPendingForBooking(adult);
        ArgumentCaptor<PatientConsent> saved = ArgumentCaptor.forClass(PatientConsent.class);
        verify(consents).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(saved.getValue().getNote()).isEqualTo("APPOINTMENT");
        verify(noticeService, never()).currentFor(any());
    }

    @Test
    void withdraw_needsConsentOnRecordAndAReason_andKeepsHistory() {
        when(consents.findFirstByHospitalIdAndPatientIdOrderByIdDesc(HOSPITAL, 10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.withdraw("PAT-A", "no longer wants"))
                .hasMessageContaining("no consent");

        PatientConsent g = new PatientConsent();
        g.setStatus("GIVEN");
        g.setNoticeVersion(2);
        when(consents.findFirstByHospitalIdAndPatientIdOrderByIdDesc(HOSPITAL, 10L)).thenReturn(Optional.of(g));
        assertThatThrownBy(() -> service.withdraw("PAT-A", " ")).isInstanceOf(IllegalArgumentException.class);

        service.withdraw("PAT-A", "Patient asked");
        ArgumentCaptor<PatientConsent> saved = ArgumentCaptor.forClass(PatientConsent.class);
        verify(consents).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo("WITHDRAWN");
        assertThat(saved.getValue().getNote()).isEqualTo("Patient asked");
        assertThat(g.getStatus()).as("the earlier consent row is not changed").isEqualTo("GIVEN");
    }

    @Test
    void view_flagsNotRecordedPatients_andConsentUnderAnOlderNotice() {
        when(consents.findByHospitalIdAndPatientIdOrderByIdDesc(HOSPITAL, 10L)).thenReturn(List.of());
        Map<String, Object> v = service.view("PAT-A");
        assertThat(v.get("status")).isEqualTo("NOT_RECORDED");
        assertThat(v.get("needsAttention")).isEqualTo(true);

        PatientConsent old = new PatientConsent();
        old.setStatus("GIVEN");
        old.setNoticeVersion(1);
        when(consents.findByHospitalIdAndPatientIdOrderByIdDesc(HOSPITAL, 10L)).thenReturn(List.of(old));
        v = service.view("PAT-A");
        assertThat(v.get("status")).isEqualTo("GIVEN");
        assertThat(v.get("needsAttention")).isEqualTo(false);
        assertThat(v.get("noticeUpdatedSinceConsent")).isEqualTo(true);
    }

    @Test
    void anotherHospitalsPatient_isNotFound() {
        when(patients.findByPublicIdAndHospitalId("PAT-X", HOSPITAL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.view("PAT-X")).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.recordConsent("PAT-X", given("PATIENT", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
