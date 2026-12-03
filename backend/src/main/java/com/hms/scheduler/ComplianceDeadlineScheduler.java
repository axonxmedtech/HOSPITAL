package com.hms.scheduler;

import com.hms.service.compliance.ComplianceDeadlineAlertService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Hourly: in-app alerts for DPDP deadlines (privacy requests, breach reports, unacknowledged notices). */
@Component
public class ComplianceDeadlineScheduler {

    private final ComplianceDeadlineAlertService service;

    public ComplianceDeadlineScheduler(ComplianceDeadlineAlertService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 20 * * * *")
    public void run() {
        service.run(LocalDateTime.now(ZoneId.systemDefault()));
    }
}
