package com.hms.service.hospital.privacy;

import com.hms.entity.Patient;
import com.hms.entity.PrivacyRequest;
import com.hms.entity.PrivacyRequestEvent;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.PatientRepository;
import com.hms.repository.PrivacyRequestEventRepository;
import com.hms.repository.PrivacyRequestRepository;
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

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PrivacyRequestServiceTest {

    @Mock PrivacyRequestRepository requests;
    @Mock PrivacyRequestEventRepository events;
    @Mock PatientRepository patients;
    @Mock PatientConsentService consentService;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;

    PrivacyRequestService service;
    Patient patient;
    static final Long HOSPITAL = 6L;

    @BeforeEach
    void setUp() {
        service = new PrivacyRequestService(requests, events, patients, consentService, securityHelper, auditLogService);
        when(securityHelper.getCurrentHospitalId()).thenReturn(HOSPITAL);
        when(securityHelper.getCurrentUserEmail()).thenReturn("admin@h.test");
        patient = new Patient();
        patient.setId(9L);
        patient.setPublicId("PAT-9");
        patient.setHospitalId(HOSPITAL);
        when(consentService.patient("PAT-9")).thenReturn(patient);
        when(patients.findByIdAndHospitalId(9L, HOSPITAL)).thenReturn(Optional.of(patient));
        when(requests.save(any())).thenAnswer(i -> {
            PrivacyRequest r = i.getArgument(0);
            if (r.getId() == null) r.setId(100L);
            return r;
        });
    }

    private PrivacyRequestService.NewRequest req(String patientId, String type) {
        return new PrivacyRequestService.NewRequest(patientId, type, "Ravi Kumar", "SELF", "9800000000",
                "Please correct my address", null, null, null);
    }

    @Test
    void create_setsA90DayDueDate_andLogsTheFirstEvent() {
        Map<String, Object> out = service.create(req("PAT-9", "correction"));
        ArgumentCaptor<PrivacyRequest> saved = ArgumentCaptor.forClass(PrivacyRequest.class);
        verify(requests).save(saved.capture());
        PrivacyRequest r = saved.getValue();
        assertThat(r.getType()).isEqualTo("CORRECTION");
        assertThat(r.getStatus()).isEqualTo("OPEN");
        assertThat(r.getHospitalId()).isEqualTo(HOSPITAL);
        assertThat(r.getPatientId()).isEqualTo(9L);
        assertThat(r.getDueAt()).isEqualTo(r.getReceivedAt().plusDays(90));
        verify(events).save(any(PrivacyRequestEvent.class));
        assertThat(out.get("patientPublicId")).isEqualTo("PAT-9");
    }

    @Test
    void create_onlyAGrievanceMayComeWithoutAPatient() {
        assertThatThrownBy(() -> service.create(req(null, "ERASURE"))).hasMessageContaining("patient");
        service.create(req(null, "GRIEVANCE"));
        verify(requests).save(any());
    }

    @Test
    void create_nominationNeedsNomineeDetails_andUnknownTypesAreRefused() {
        assertThatThrownBy(() -> service.create(req("PAT-9", "NOMINATION"))).hasMessageContaining("nominee");
        assertThatThrownBy(() -> service.create(req("PAT-9", "DELETE_EVERYTHING"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void create_forAnotherHospitalsPatient_isNotFound() {
        when(consentService.patient("PAT-X")).thenThrow(new ResourceNotFoundException("Patient not found"));
        assertThatThrownBy(() -> service.create(req("PAT-X", "ACCESS"))).isInstanceOf(ResourceNotFoundException.class);
        verify(requests, never()).save(any());
    }

    private PrivacyRequest stored(String status) {
        PrivacyRequest r = new PrivacyRequest();
        r.setId(5L);
        r.setHospitalId(HOSPITAL);
        r.setPatientId(9L);
        r.setType("ERASURE");
        r.setStatus(status);
        r.setReceivedAt(LocalDateTime.now().minusDays(100));
        r.setDueAt(LocalDateTime.now().minusDays(10));
        when(requests.findByIdAndHospitalId(5L, HOSPITAL)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void closingNeedsAWrittenOutcome_andIsFinal() {
        PrivacyRequest r = stored("IN_PROGRESS");
        assertThatThrownBy(() -> service.changeStatus(5L, "REJECTED", null)).hasMessageContaining("refused");
        service.changeStatus(5L, "REJECTED", "Medical records must be kept for 3 years after the last visit");
        assertThat(r.getStatus()).isEqualTo("REJECTED");
        assertThat(r.getResolution()).contains("Medical records");
        assertThat(r.getClosedBy()).isEqualTo("admin@h.test");
        assertThatThrownBy(() -> service.changeStatus(5L, "IN_PROGRESS", null)).hasMessageContaining("closed");
    }

    @Test
    void aRequestCannotBeReopened_butNotesCanBeAdded() {
        stored("IN_PROGRESS");
        assertThatThrownBy(() -> service.changeStatus(5L, "OPEN", null)).hasMessageContaining("reopened");
        service.changeStatus(5L, "IN_PROGRESS", "Called the patient");
        verify(events, atLeastOnce()).save(any(PrivacyRequestEvent.class));
    }

    @Test
    void anotherHospitalsRequest_isNotFound() {
        when(requests.findByIdAndHospitalId(77L, HOSPITAL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(77L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.changeStatus(77L, "COMPLETED", "done")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void overdueIsFlaggedOnlyWhileOpen() {
        stored("OPEN");
        assertThat(service.detail(5L).get("overdue")).isEqualTo(true);
    }
}
