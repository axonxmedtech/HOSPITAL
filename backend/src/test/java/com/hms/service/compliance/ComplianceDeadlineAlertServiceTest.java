package com.hms.service.compliance;

import com.hms.entity.DeadlineAlert;
import com.hms.entity.IncidentFacilityNotice;
import com.hms.entity.PrivacyRequest;
import com.hms.entity.SecurityIncident;
import com.hms.entity.User;
import com.hms.repository.DeadlineAlertRepository;
import com.hms.repository.IncidentFacilityNoticeRepository;
import com.hms.repository.PrivacyRequestRepository;
import com.hms.repository.SecurityIncidentRepository;
import com.hms.repository.UserRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ComplianceDeadlineAlertServiceTest {

    @Mock PrivacyRequestRepository requests;
    @Mock SecurityIncidentRepository incidents;
    @Mock IncidentFacilityNoticeRepository notices;
    @Mock DeadlineAlertRepository sent;
    @Mock UserRepository users;
    @Mock NotificationService notificationService;

    ComplianceDeadlineAlertService service;
    final LocalDateTime now = LocalDateTime.of(2026, 12, 2, 12, 0);

    @BeforeEach
    void setUp() {
        service = new ComplianceDeadlineAlertService(requests, incidents, notices, sent, users, notificationService);
        when(requests.findByStatusInAndDueAtBefore(any(), any())).thenReturn(List.of());
        when(incidents.facilityIncidentsAwaitingBoard(any())).thenReturn(List.of());
        when(notices.findByAcknowledgedAtIsNullAndNotifiedAtBefore(any())).thenReturn(List.of());
        User admin = new User();
        admin.setId(70L);
        when(users.findByHospitalIdAndRoleAndIsActiveTrue(7L, "HOSPITAL_ADMIN")).thenReturn(List.of(admin));
    }

    private PrivacyRequest request(LocalDateTime due) {
        PrivacyRequest r = new PrivacyRequest();
        r.setId(1L);
        r.setHospitalId(7L);
        r.setType("ERASURE");
        r.setDueAt(due);
        return r;
    }

    @Test
    void aRequestDueSoonAlertsTheAdmins_once() {
        when(requests.findByStatusInAndDueAtBefore(any(), eq(now.plusDays(7)))).thenReturn(List.of(request(now.plusDays(3))));
        assertThat(service.run(now)).isEqualTo(1);
        ArgumentCaptor<DeadlineAlert> a = ArgumentCaptor.forClass(DeadlineAlert.class);
        verify(sent).saveAndFlush(a.capture());
        assertThat(a.getValue().getStage()).isEqualTo("DUE_SOON");
        verify(notificationService).create(eq(70L), eq(7L), eq("COMPLIANCE_DEADLINE"), eq("Privacy request due soon"),
                anyString(), eq("PRIVACY_REQUEST"), eq(1L));

        when(sent.existsByKindAndRefIdAndStage("PRIVACY_REQUEST", 1L, "DUE_SOON")).thenReturn(true);
        assertThat(service.run(now)).as("already sent").isZero();
    }

    @Test
    void anOverdueRequestIsItsOwnStage() {
        when(requests.findByStatusInAndDueAtBefore(any(), any())).thenReturn(List.of(request(now.minusDays(1))));
        when(sent.existsByKindAndRefIdAndStage("PRIVACY_REQUEST", 1L, "DUE_SOON")).thenReturn(true);
        assertThat(service.run(now)).isEqualTo(1);
        verify(notificationService).create(anyLong(), anyLong(), anyString(), eq("Privacy request overdue"), anyString(), any(), any());
    }

    @Test
    void aFacilityBreachWithoutABoardReportAlertsBeforeAndAfter72h() {
        SecurityIncident i = new SecurityIncident();
        i.setId(4L);
        i.setHospitalId(7L);
        i.setTitle("Lost file");
        i.setDetectedAt(now.minusHours(50));
        when(incidents.facilityIncidentsAwaitingBoard(now.minusHours(48))).thenReturn(List.of(i));
        service.run(now);
        verify(notificationService).create(anyLong(), anyLong(), anyString(),
                eq("Breach report to the Board due within 24 hours"), anyString(), any(), any());

        i.setDetectedAt(now.minusHours(80));
        service.run(now);
        verify(notificationService).create(anyLong(), anyLong(), anyString(),
                eq("Breach report to the Board is overdue"), anyString(), any(), any());
    }

    @Test
    void anUnacknowledgedNoticeIsChased() {
        IncidentFacilityNotice n = new IncidentFacilityNotice();
        n.setId(9L);
        n.setHospitalId(7L);
        when(notices.findByAcknowledgedAtIsNullAndNotifiedAtBefore(now.minusHours(24))).thenReturn(List.of(n));
        assertThat(service.run(now)).isEqualTo(1);
    }

    @Test
    void aConcurrentRunThatAlreadyRecordedTheAlertSendsNothing() {
        when(requests.findByStatusInAndDueAtBefore(any(), any())).thenReturn(List.of(request(now.plusDays(1))));
        when(sent.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("dup"));
        assertThat(service.run(now)).isZero();
        verify(notificationService, never()).create(any(), any(), any(), any(), any(), any(), any());
    }
}
