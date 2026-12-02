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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/**
 * In-app alerts to a facility's admins before and after a DPDP deadline is missed (no email/SMS
 * exists yet). Each alert goes out once per stage (deadline_alerts), so the hourly run never
 * repeats itself:
 * <ul>
 *   <li>a patient's privacy request due within 7 days, and once overdue (90-day limit);</li>
 *   <li>the facility's own personal-data incident with no Data Protection Board report 48 h after
 *       detection (24 h left of 72), and once overdue;</li>
 *   <li>an AxonX security notice still unacknowledged after 24 h.</li>
 * </ul>
 */
@Service
public class ComplianceDeadlineAlertService {

    private static final Logger log = LoggerFactory.getLogger(ComplianceDeadlineAlertService.class);
    static final String DUE_SOON = "DUE_SOON";
    static final String OVERDUE = "OVERDUE";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final PrivacyRequestRepository requests;
    private final SecurityIncidentRepository incidents;
    private final IncidentFacilityNoticeRepository notices;
    private final DeadlineAlertRepository sent;
    private final UserRepository users;
    private final NotificationService notificationService;

    public ComplianceDeadlineAlertService(PrivacyRequestRepository requests, SecurityIncidentRepository incidents,
                                          IncidentFacilityNoticeRepository notices, DeadlineAlertRepository sent,
                                          UserRepository users, NotificationService notificationService) {
        this.requests = requests;
        this.incidents = incidents;
        this.notices = notices;
        this.sent = sent;
        this.users = users;
        this.notificationService = notificationService;
    }

    /** One pass over every facility. Returns how many alerts were sent. */
    public int run(LocalDateTime now) {
        int count = 0;
        for (PrivacyRequest r : requests.findByStatusInAndDueAtBefore(
                Set.of(PrivacyRequest.OPEN, PrivacyRequest.IN_PROGRESS), now.plusDays(7))) {
            boolean overdue = r.getDueAt().isBefore(now);
            count += alert(r.getHospitalId(), "PRIVACY_REQUEST", r.getId(), overdue ? OVERDUE : DUE_SOON,
                    overdue ? "Privacy request overdue" : "Privacy request due soon",
                    "A patient's " + r.getType().toLowerCase() + " request " + (overdue ? "was" : "is")
                            + " due on " + r.getDueAt().format(DAY) + ". Settings → Privacy Requests.",
                    "PRIVACY_REQUEST");
        }
        for (SecurityIncident i : incidents.facilityIncidentsAwaitingBoard(now.minusHours(48))) {
            boolean overdue = i.getDetectedAt().plusHours(72).isBefore(now);
            count += alert(i.getHospitalId(), "INCIDENT_BOARD", i.getId(), overdue ? OVERDUE : DUE_SOON,
                    overdue ? "Breach report to the Board is overdue" : "Breach report to the Board due within 24 hours",
                    "INC-" + i.getId() + " (" + i.getTitle() + "): report it to the Data Protection Board "
                            + "and tell the affected patients. Settings → Security Incidents.",
                    "SECURITY_INCIDENT");
        }
        for (IncidentFacilityNotice n : notices.findByAcknowledgedAtIsNullAndNotifiedAtBefore(now.minusHours(24))) {
            count += alert(n.getHospitalId(), "INCIDENT_NOTICE", n.getId(), OVERDUE,
                    "Security notice not yet acknowledged",
                    "AxonX sent a security notice that may need a Data Protection Board report within 72 hours. "
                            + "Settings → Security Incidents.",
                    "SECURITY_INCIDENT_NOTICE");
        }
        return count;
    }

    private int alert(Long hospitalId, String kind, Long refId, String stage, String title, String message,
                      String referenceType) {
        if (hospitalId == null || sent.existsByKindAndRefIdAndStage(kind, refId, stage)) return 0;
        DeadlineAlert a = new DeadlineAlert();
        a.setHospitalId(hospitalId);
        a.setKind(kind);
        a.setRefId(refId);
        a.setStage(stage);
        a.setSentAt(LocalDateTime.now(java.time.ZoneId.systemDefault()));
        try {
            sent.saveAndFlush(a);
        } catch (RuntimeException dup) {
            return 0; // another run got there first
        }
        List<User> admins = users.findByHospitalIdAndRoleAndIsActiveTrue(hospitalId, "HOSPITAL_ADMIN");
        for (User admin : admins) {
            notificationService.create(admin.getId(), hospitalId, "COMPLIANCE_DEADLINE", title, message, referenceType, refId);
        }
        log.info("compliance alert {} {} #{} -> hospital {} ({} admins)", kind, stage, refId, hospitalId, admins.size());
        return 1;
    }
}
