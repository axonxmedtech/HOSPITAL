package com.hms.controller.hospital;

import com.hms.audit.PatientRecordAccess;
import com.hms.dto.ApiResponse;
import com.hms.entity.Patient;
import com.hms.entity.PatientPrivacyNotice;
import com.hms.service.hospital.privacy.ConsentChoice;
import com.hms.service.hospital.privacy.PatientConsentService;
import com.hms.service.hospital.privacy.PatientNoticeService;
import com.hms.service.pdf.PrivacyConsentPdfService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Patient privacy (DPDP Phase 2): the facility's notice and grievance officer, and each patient's
 * consent. Hospital and clinic; never pharmacy (no patient register there). Not module-gated:
 * every facility that registers patients owes them a notice.
 */
@RestController
public class PatientPrivacyController {

    private static final String DESK = "hasAnyRole('HOSPITAL_ADMIN', 'RECEPTIONIST', 'DOCTOR')";

    private final PatientNoticeService noticeService;
    private final PatientConsentService consentService;
    private final PrivacyConsentPdfService pdfService;

    public PatientPrivacyController(PatientNoticeService noticeService, PatientConsentService consentService,
                                    PrivacyConsentPdfService pdfService) {
        this.noticeService = noticeService;
        this.consentService = consentService;
        this.pdfService = pdfService;
    }

    // ---------- notice ----------

    @GetMapping({"/hospital/privacy/notice", "/clinic/privacy/notice"})
    @PreAuthorize(DESK)
    public ResponseEntity<ApiResponse<PatientPrivacyNotice>> currentNotice() {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.current()));
    }

    @GetMapping({"/hospital/privacy/notices", "/clinic/privacy/notices"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<List<PatientPrivacyNotice>>> versions() {
        noticeService.current();
        return ResponseEntity.ok(ApiResponse.ok(noticeService.versions()));
    }

    @PostMapping({"/hospital/privacy/notices/draft", "/clinic/privacy/notices/draft"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<PatientPrivacyNotice>> openDraft(
            @RequestParam(defaultValue = "false") boolean fromTemplate) {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.openDraft(fromTemplate)));
    }

    @PutMapping({"/hospital/privacy/notices/{id}", "/clinic/privacy/notices/{id}"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<PatientPrivacyNotice>> updateDraft(@PathVariable Long id,
                                                                         @RequestBody NoticeRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Draft saved",
                noticeService.updateDraft(id, req.contentEn(), req.contentHi(), req.contentMr(), req.changeSummary())));
    }

    @PostMapping({"/hospital/privacy/notices/{id}/publish", "/clinic/privacy/notices/{id}/publish"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<PatientPrivacyNotice>> publish(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Published", noticeService.publish(id)));
    }

    // The grievance officer is also set by a standalone pharmacy (printed on its tax invoice),
    // so these two -- and only these two -- are reachable from /pharmacy.
    @GetMapping({"/hospital/privacy/settings", "/clinic/privacy/settings", "/pharmacy/privacy/settings"})
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'RECEPTIONIST', 'DOCTOR', 'PHARMACIST')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> settings() {
        return ResponseEntity.ok(ApiResponse.ok(noticeService.settings()));
    }

    @PutMapping({"/hospital/privacy/settings", "/clinic/privacy/settings", "/pharmacy/privacy/settings"})
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSettings(@RequestBody SettingsRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Saved",
                noticeService.updateSettings(req.grievanceOfficerName(), req.grievanceOfficerEmail(),
                        req.grievanceOfficerPhone())));
    }

    // ---------- patient consent ----------

    @GetMapping({"/hospital/patients/{publicId}/privacy-consent", "/clinic/patients/{publicId}/privacy-consent"})
    @PreAuthorize(DESK)
    public ResponseEntity<ApiResponse<Map<String, Object>>> consent(@PathVariable String publicId) {
        return ResponseEntity.ok(ApiResponse.ok(consentService.view(publicId)));
    }

    @PostMapping({"/hospital/patients/{publicId}/privacy-consent", "/clinic/patients/{publicId}/privacy-consent"})
    @PreAuthorize(DESK)
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordConsent(@PathVariable String publicId,
                                                                   @RequestBody ConsentChoice choice) {
        return ResponseEntity.ok(ApiResponse.ok("Consent recorded", consentService.recordConsent(publicId, choice)));
    }

    @PostMapping({"/hospital/patients/{publicId}/privacy-consent/withdraw",
            "/clinic/patients/{publicId}/privacy-consent/withdraw"})
    @PreAuthorize(DESK)
    public ResponseEntity<ApiResponse<Map<String, Object>>> withdraw(@PathVariable String publicId,
                                                                     @RequestBody WithdrawRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Consent withdrawn", consentService.withdraw(publicId, req.reason())));
    }

    @GetMapping({"/hospital/patients/{publicId}/privacy-consent/pdf", "/clinic/patients/{publicId}/privacy-consent/pdf"})
    @PreAuthorize(DESK)
    @PatientRecordAccess(kind = PatientRecordAccess.Kind.PATIENT, action = PatientRecordAccess.Action.PRINT,
            label = "PRIVACY_CONSENT_SLIP")
    public ResponseEntity<byte[]> slip(@PathVariable String publicId,
                                       @RequestParam(defaultValue = "EN") String lang) {
        Patient p = consentService.patient(publicId);
        byte[] pdf = pdfService.noticeAndSlip(noticeService.currentFor(p.getHospitalId()), p, lang.toUpperCase());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=privacy-consent.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    public record NoticeRequest(String contentEn, String contentHi, String contentMr, String changeSummary) {
    }

    public record SettingsRequest(String grievanceOfficerName, String grievanceOfficerEmail,
                                  String grievanceOfficerPhone) {
    }

    public record WithdrawRequest(String reason) {
    }
}
