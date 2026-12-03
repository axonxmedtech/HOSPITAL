package com.hms.service.hospital;

import com.hms.entity.Doctor;
import com.hms.entity.LabOrder;
import com.hms.entity.MedicalRecord;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.DoctorRepository;
import com.hms.repository.LabOrderRepository;
import com.hms.repository.MedicalRecordRepository;
import com.hms.repository.PatientRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpdLabOrderServiceTest {

    @Mock LabOrderRepository labOrders;
    @Mock MedicalRecordRepository medicalRecords;
    @Mock PatientRepository patients;
    @Mock DoctorRepository doctors;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;
    @InjectMocks OpdLabOrderService service;

    @BeforeEach
    void tenant() {
        lenient().when(securityHelper.getCurrentHospitalId()).thenReturn(7L);
        lenient().when(securityHelper.getCurrentUserEmail()).thenReturn("desk@h.test");
        lenient().when(labOrders.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private static LabOrder opdOrder(String status) {
        LabOrder o = new LabOrder();
        o.setPublicId("lab-1");
        o.setHospitalId(7L);
        o.setPatientId(3L);
        o.setMedicalRecordId(50L);
        o.setTestName("CBC");
        o.setStatus(status);
        return o;
    }

    private static MedicalRecord recordBy(Long doctorId) {
        MedicalRecord r = new MedicalRecord();
        r.setId(50L);
        r.setHospitalId(7L);
        r.setDoctorId(doctorId);
        return r;
    }

    @Test
    void desk_recordsAResult_andItIsAudited() {
        when(securityHelper.getCurrentUserRole()).thenReturn("RECEPTIONIST");
        LabOrder o = opdOrder("ORDERED");
        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(o));

        Map<String, Object> v = service.recordResult("lab-1", "  Hb 13.2 g/dL  ");

        assertThat(v.get("status")).isEqualTo("COMPLETED");
        assertThat(o.getResultText()).isEqualTo("Hb 13.2 g/dL");
        assertThat(o.getResultBy()).isEqualTo("RECEPTIONIST (desk@h.test)");
        verify(auditLogService).logAction(eq("OPD_LAB_RESULT"), anyString(), eq("desk@h.test"), eq(7L),
                eq("LAB_ORDER"), eq("lab-1"), isNull());
    }

    @Test
    void correctingAResult_keepsTheOldTextInTheAudit() {
        when(securityHelper.getCurrentUserRole()).thenReturn("HOSPITAL_ADMIN");
        LabOrder o = opdOrder("COMPLETED");
        o.setResultText("Hb 3.2");
        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(o));

        service.recordResult("lab-1", "Hb 13.2");

        verify(auditLogService).logAction(eq("OPD_LAB_RESULT_CORRECTED"), eq("CBC (was: Hb 3.2)"), anyString(),
                eq(7L), eq("LAB_ORDER"), eq("lab-1"), isNull());
    }

    @Test
    void aCancelledTest_takesNoResult_andAnEmptyResultIsRefused() {
        when(securityHelper.getCurrentUserRole()).thenReturn("RECEPTIONIST");
        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(opdOrder("CANCELLED")));
        assertThatThrownBy(() -> service.recordResult("lab-1", "x")).hasMessageContaining("cancelled");

        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(opdOrder("ORDERED")));
        assertThatThrownBy(() -> service.recordResult("lab-1", "   ")).hasMessageContaining("Enter the result");
        verify(labOrders, never()).save(any());
    }

    @Test
    void anInpatientInvestigation_orAnotherHospitalsTest_isNotFoundHere() {
        LabOrder ipd = opdOrder("ORDERED");
        ipd.setIpdAdmissionId(9L);
        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(ipd));
        assertThatThrownBy(() -> service.recordResult("lab-1", "x")).isInstanceOf(ResourceNotFoundException.class);

        when(labOrders.findByPublicIdAndHospitalId("other", 7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.recordResult("other", "x")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aDoctor_actsOnlyOnTheirOwnConsultationsTests() {
        when(securityHelper.getCurrentUserRole()).thenReturn("DOCTOR");
        Doctor me = new Doctor();
        me.setId(11L);
        when(doctors.findByEmailAndHospitalId("desk@h.test", 7L)).thenReturn(Optional.of(me));
        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(opdOrder("ORDERED")));
        when(medicalRecords.findByHospitalIdAndIdIn(7L, List.of(50L))).thenReturn(List.of(recordBy(12L)));

        assertThatThrownBy(() -> service.recordResult("lab-1", "x")).isInstanceOf(AccessDeniedException.class);

        when(medicalRecords.findByHospitalIdAndIdIn(7L, List.of(50L))).thenReturn(List.of(recordBy(11L)));
        assertThat(service.recordResult("lab-1", "ok").get("status")).isEqualTo("COMPLETED");
    }

    @Test
    void onlyADoctorOrAdmin_cancels_andAReasonIsRequired() {
        when(securityHelper.getCurrentUserRole()).thenReturn("RECEPTIONIST");
        assertThatThrownBy(() -> service.cancel("lab-1", "wrong test")).isInstanceOf(AccessDeniedException.class);

        when(securityHelper.getCurrentUserRole()).thenReturn("HOSPITAL_ADMIN");
        LabOrder o = opdOrder("ORDERED");
        when(labOrders.findByPublicIdAndHospitalId("lab-1", 7L)).thenReturn(Optional.of(o));
        assertThatThrownBy(() -> service.cancel("lab-1", " ")).hasMessageContaining("why");

        service.cancel("lab-1", "Patient declined");
        assertThat(o.getStatus()).isEqualTo("CANCELLED");
        assertThat(o.getCancelReason()).isEqualTo("Patient declined");
    }

    @Test
    void list_pendingIsTheDefault_andAnUnknownViewIsRefused() {
        when(securityHelper.getCurrentUserRole()).thenReturn("RECEPTIONIST");
        Page<LabOrder> empty = new PageImpl<>(List.of());
        when(labOrders.searchOpd(eq(7L), eq(List.of("ORDERED", "SAMPLE_COLLECTED")), isNull(), isNull(), isNull(),
                isNull(), any())).thenReturn(empty);

        assertThat(service.list(null, null, null, null, 0, 20).get("content")).isEqualTo(List.of());
        assertThatThrownBy(() -> service.list("SOON", null, null, null, 0, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
