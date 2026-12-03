package com.hms.service.hospital;

import com.hms.dto.MedicationAdminRequest;
import com.hms.entity.IpdAdmission;
import com.hms.entity.MedicationAdministration;
import com.hms.entity.Prescription;
import com.hms.repository.IpdAdmissionRepository;
import com.hms.repository.MedicationAdministrationRepository;
import com.hms.repository.PrescriptionRepository;
import com.hms.security.NurseAccessGuard;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MedicationAdministrationServiceTest {

    @Mock MedicationAdministrationRepository marRepository;
    @Mock PrescriptionRepository prescriptionRepository;
    @Mock IpdAdmissionRepository ipdAdmissionRepository;
    @Mock SecurityContextHelper securityHelper;
    @Mock NurseAccessGuard nurseAccessGuard;
    @Mock com.hms.security.NurseWriteAccess nurseWriteAccess;
    @Mock com.hms.security.PerformingNurseResolver performingNurseResolver;
    @Mock AuditLogService auditLogService;

    @Mock com.hms.service.RealtimeNotifier notifier;
    // Who may record (Settings) and stock for GIVEN doses; empty settings = every clinical role.
    @Mock com.hms.repository.HospitalSettingRepository hospitalSettingRepository;
    @Mock HospitalStaffing staffing;
    @Mock MedicationStockService medicationStock;
    @Mock com.hms.repository.StockMovementRepository stockMovementRepository;

    @Mock FormAccessService formAccessService;

    @InjectMocks MedicationAdministrationService service;

    /** Default: a hospital without nurses, so every recording role applies (the old default). */
    @BeforeEach
    void noNurses() {
        lenient().when(staffing.of(any())).thenReturn(new HospitalStaffing.Snapshot(true, false, false, false, false));
    }

    @Test
    void record_isRefused_whenFilesAndAccessMakesMedicationReadOnlyForTheRole() {
        when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        when(ipdAdmissionRepository.findById(1L)).thenReturn(Optional.of(admission()));
        org.mockito.Mockito.doThrow(new org.springframework.security.access.AccessDeniedException(
                        "You do not have edit access to this form"))
                .when(formAccessService).assertCanEdit("MEDICATION");

        assertThatThrownBy(() -> service.record(req(10L, "GIVEN")))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        verify(marRepository, org.mockito.Mockito.never()).save(any());
    }

    @org.junit.jupiter.api.BeforeEach
    void actAsNurse() {
        org.mockito.Mockito.lenient().when(securityHelper.getCurrentUserRole()).thenReturn("NURSE");
    }

    private IpdAdmission admission() {
        IpdAdmission a = new IpdAdmission();
        a.setStatus("ADMITTED");
        a.setId(1L);
        a.setHospitalId(7L);
        a.setPatientId(500L);
        a.setIpdNumber("IPD-1");
        return a;
    }

    private Prescription prescription(Long id) {
        Prescription p = new Prescription();
        p.setId(id);
        p.setHospitalId(7L);
        p.setStatus("ACTIVE");
        p.setMedicineName("Paracetamol");
        return p;
    }

    private MedicationAdminRequest req(Long presId, String status) {
        MedicationAdminRequest r = new MedicationAdminRequest();
        r.setIpdAdmissionId(1L);
        r.setPrescriptionId(presId);
        r.setStatus(status);
        return r;
    }

    @Test
    void record_savesGiven_andDefaultsAdministeredTime() {
        when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        when(securityHelper.getCurrentUserId()).thenReturn(20L);
        when(ipdAdmissionRepository.findById(1L)).thenReturn(Optional.of(admission()));
        when(prescriptionRepository.findByIpdAdmissionIdAndStatus(1L, "ACTIVE"))
                .thenReturn(List.of(prescription(10L)));
        when(marRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(performingNurseResolver.resolve(any())).thenReturn(20L);

        MedicationAdministration saved = service.record(req(10L, "GIVEN"));

        verify(nurseWriteAccess).assertCanWriteFor(1L);
        assertThat(saved.getStatus()).isEqualTo("GIVEN");
        assertThat(saved.getAdministeredTime()).isNotNull(); // defaulted
        assertThat(saved.getPrescriptionId()).isEqualTo(10L);
        assertThat(saved.getPatientId()).isEqualTo(500L);
        assertThat(saved.getNurseUserId()).isEqualTo(20L);
    }

    @Test
    void record_savesRefused_withoutRequiringTime() {
        when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        when(securityHelper.getCurrentUserId()).thenReturn(20L);
        when(ipdAdmissionRepository.findById(1L)).thenReturn(Optional.of(admission()));
        when(prescriptionRepository.findByIpdAdmissionIdAndStatus(1L, "ACTIVE"))
                .thenReturn(List.of(prescription(10L)));
        when(marRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(performingNurseResolver.resolve(any())).thenReturn(20L);

        MedicationAdministration saved = service.record(req(10L, "REFUSED"));

        assertThat(saved.getStatus()).isEqualTo("REFUSED");
        assertThat(saved.getAdministeredTime()).isNull();
    }

    @Test
    void record_rejectsInvalidStatus() {
        when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        when(ipdAdmissionRepository.findById(1L)).thenReturn(Optional.of(admission()));

        assertThatThrownBy(() -> service.record(req(10L, "MAYBE")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid administration status");
    }

    @Test
    void record_rejectsPrescriptionNotActiveForAdmission() {
        when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        when(ipdAdmissionRepository.findById(1L)).thenReturn(Optional.of(admission()));
        when(prescriptionRepository.findByIpdAdmissionIdAndStatus(1L, "ACTIVE"))
                .thenReturn(List.of(prescription(99L))); // different id

        assertThatThrownBy(() -> service.record(req(10L, "GIVEN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not an active order");
        verify(marRepository, never()).save(any());
    }

    @Test
    void record_deniedWhenNotAssigned() {
        when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        when(ipdAdmissionRepository.findById(1L)).thenReturn(Optional.of(admission()));
        doThrow(new AccessDeniedException("no")).when(nurseWriteAccess).assertCanWriteFor(1L);

        assertThatThrownBy(() -> service.record(req(10L, "GIVEN")))
                .isInstanceOf(AccessDeniedException.class);
        verify(marRepository, never()).save(any());
    }


    @Test
    void recordingRoles_default_leavesReceptionOut_onlyWhereTheHospitalHasNurses() {
        when(hospitalSettingRepository.findByHospital_Id(any())).thenReturn(java.util.Optional.empty());
        when(staffing.of(1L)).thenReturn(new HospitalStaffing.Snapshot(true, false, true, true, false));
        when(staffing.of(2L)).thenReturn(new HospitalStaffing.Snapshot(true, false, false, false, false));

        org.assertj.core.api.Assertions.assertThat(service.recordingRoles(1L))
                .doesNotContain("RECEPTIONIST").contains("NURSE", "DOCTOR");
        org.assertj.core.api.Assertions.assertThat(service.recordingRoles(2L)).contains("RECEPTIONIST");
    }

    @Test
    void recordingRoles_anExplicitChoiceIncludingReception_isKept() {
        com.hms.entity.HospitalSetting hs = new com.hms.entity.HospitalSetting();
        hs.setMedRecordRoles("NURSE,RECEPTIONIST");
        when(hospitalSettingRepository.findByHospital_Id(1L)).thenReturn(java.util.Optional.of(hs));

        org.assertj.core.api.Assertions.assertThat(service.recordingRoles(1L)).containsExactly("NURSE", "RECEPTIONIST");
    }
}
