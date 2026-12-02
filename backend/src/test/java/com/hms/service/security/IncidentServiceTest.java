package com.hms.service.security;

import com.hms.entity.Hospital;
import com.hms.entity.IncidentFacilityNotice;
import com.hms.entity.SecurityIncident;
import com.hms.entity.User;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.HospitalRepository;
import com.hms.repository.IncidentFacilityNoticeRepository;
import com.hms.repository.SecurityIncidentEventRepository;
import com.hms.repository.SecurityIncidentRepository;
import com.hms.repository.UserRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.service.hospital.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IncidentServiceTest {

    @Mock SecurityIncidentRepository incidents;
    @Mock SecurityIncidentEventRepository events;
    @Mock IncidentFacilityNoticeRepository notices;
    @Mock HospitalRepository hospitals;
    @Mock UserRepository users;
    @Mock NotificationService notificationService;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;

    IncidentService service;

    @BeforeEach
    void setUp() {
        service = new IncidentService(incidents, events, notices, hospitals, users, notificationService,
                securityHelper, auditLogService);
        when(securityHelper.getCurrentUserEmail()).thenReturn("sa@axonx.test");
        when(incidents.save(any())).thenAnswer(i -> {
            SecurityIncident x = i.getArgument(0);
            if (x.getId() == null) x.setId(1L);
            return x;
        });
        when(notices.findByIncidentIdOrderByIdAsc(anyLong())).thenReturn(List.of());
    }

    private IncidentService.IncidentInput input(LocalDateTime detected, boolean personal, boolean certIn) {
        return new IncidentService.IncidentInput("Leaked backup link", "A backup URL was posted publicly",
                "high", detected, personal, "patients, bills", 120, certIn);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> clock(Map<String, Object> view, String key) {
        return ((List<Map<String, Object>>) view.get("deadlines")).stream()
                .filter(d -> key.equals(d.get("key"))).findFirst().orElse(null);
    }

    @Test
    void platformIncident_runsTheCertIn6hAndFacility24hClocks() {
        Map<String, Object> v = service.create(null, input(LocalDateTime.now().minusHours(7), true, true));
        assertThat(clock(v, "CERT_IN").get("state")).isEqualTo("OVERDUE");
        assertThat(clock(v, "FACILITIES").get("state")).isEqualTo("PENDING");
        assertThat(clock(v, "BOARD")).as("the Board report is the facility's").isNull();
        assertThat(v.get("severity")).isEqualTo("HIGH");
    }

    @Test
    void facilityIncident_runsTheBoard72hClock_andCannotClaimCertIn() {
        Map<String, Object> v = service.create(5L, input(LocalDateTime.now().minusHours(1), true, true));
        assertThat(clock(v, "BOARD").get("state")).isEqualTo("PENDING");
        assertThat(clock(v, "PRINCIPALS")).isNotNull();
        assertThat(clock(v, "CERT_IN")).isNull();
        ArgumentCaptor<SecurityIncident> saved = ArgumentCaptor.forClass(SecurityIncident.class);
        verify(incidents).save(saved.capture());
        assertThat(saved.getValue().getHospitalId()).isEqualTo(5L);
        assertThat(saved.getValue().getCertInRequired()).isFalse();
    }

    @Test
    void aLateReportIsRecordedAsLate() {
        SecurityIncident i = new SecurityIncident();
        i.setId(3L);
        i.setDetectedAt(LocalDateTime.now().minusHours(10));
        i.setCertInRequired(true);
        i.setPersonalDataAffected(false);
        i.setStatus("OPEN");
        when(incidents.findPlatformIncident(3L)).thenReturn(Optional.of(i));
        Map<String, Object> v = service.recordReport(null, 3L, "CERT_IN", LocalDateTime.now().minusHours(1), "CERT-In ack 123");
        assertThat(clock(v, "CERT_IN").get("state")).isEqualTo("LATE");
        assertThat(i.getCertInReference()).isEqualTo("CERT-In ack 123");
    }

    @Test
    void aFacilityCannotFileTheCertInReport_orSeeAnotherFacilitysIncident() {
        SecurityIncident i = new SecurityIncident();
        i.setId(4L);
        i.setHospitalId(5L);
        i.setDetectedAt(LocalDateTime.now().minusHours(1));
        when(incidents.findByIdAndHospitalId(4L, 5L)).thenReturn(Optional.of(i));
        when(incidents.findByIdAndHospitalId(4L, 6L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.recordReport(5L, 4L, "CERT_IN", null, null)).hasMessageContaining("AxonX");
        assertThatThrownBy(() -> service.detail(6L, 4L)).isInstanceOf(ResourceNotFoundException.class);
        verify(incidents, never()).findPlatformIncident(4L);
    }

    @Test
    void statusOnlyMovesForward_andClosingNeedsCauseAndFix() {
        SecurityIncident i = new SecurityIncident();
        i.setId(3L);
        i.setStatus("CONTAINED");
        i.setDetectedAt(LocalDateTime.now().minusHours(2));
        i.setPersonalDataAffected(false);
        when(incidents.findPlatformIncident(3L)).thenReturn(Optional.of(i));
        assertThatThrownBy(() -> service.update(null, 3L, new IncidentService.IncidentUpdate("OPEN", null, null, null, null, null, null, null)))
                .hasMessageContaining("forward");
        assertThatThrownBy(() -> service.update(null, 3L, new IncidentService.IncidentUpdate("CLOSED", null, null, null, null, null, null, null)))
                .hasMessageContaining("root cause");
        service.update(null, 3L, new IncidentService.IncidentUpdate("CLOSED", null, null, null, null, null,
                "Public bucket", "Bucket made private, keys rotated"));
        assertThat(i.getStatus()).isEqualTo("CLOSED");
        assertThat(i.getClosedBy()).isEqualTo("sa@axonx.test");
    }

    @Test
    void notifyingFacilities_createsOneNoticeEach_andAlertsTheirAdmins() {
        SecurityIncident i = new SecurityIncident();
        i.setId(3L);
        i.setTitle("Leak");
        i.setDetectedAt(LocalDateTime.now().minusHours(2));
        i.setPersonalDataAffected(true);
        when(incidents.findPlatformIncident(3L)).thenReturn(Optional.of(i));
        Hospital h = new Hospital();
        h.setId(5L);
        h.setName("Sunrise");
        when(hospitals.findByPublicId("H-5")).thenReturn(Optional.of(h));
        when(notices.findByIncidentIdAndHospitalId(3L, 5L)).thenReturn(Optional.empty());
        User admin = new User();
        admin.setId(50L);
        when(users.findByHospitalIdAndRoleAndIsActiveTrue(5L, "HOSPITAL_ADMIN")).thenReturn(List.of(admin));

        assertThatThrownBy(() -> service.notifyFacilities(3L, List.of("H-5"), "short")).isInstanceOf(IllegalArgumentException.class);
        service.notifyFacilities(3L, List.of("H-5", "H-5"), "Your patients' contact data may have been exposed.");

        verify(notices, times(1)).save(any(IncidentFacilityNotice.class));
        verify(notificationService).create(eq(50L), eq(5L), eq("SECURITY_INCIDENT"), any(), any(), any(), any());
    }

    @Test
    void acknowledging_isScopedToTheFacility() {
        when(notices.findByIdAndHospitalId(9L, 6L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.acknowledge(6L, 9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void detectionInTheFutureIsRefused() {
        assertThatThrownBy(() -> service.create(null, input(LocalDateTime.now().plusDays(1), false, false)))
                .hasMessageContaining("future");
    }
}
