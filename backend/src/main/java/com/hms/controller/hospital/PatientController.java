package com.hms.controller.hospital;

import com.hms.audit.PatientRecordAccess;
import com.hms.exception.ResourceNotFoundException;

import com.hms.entity.Patient;
import com.hms.service.hospital.PatientService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@RestController
@RequestMapping({"/hospital/patients", "/clinic/patients", "/pharmacy/patients"})
public class PatientController {

    @Autowired
    private PatientService patientService;

    @Autowired
    private com.hms.service.hospital.PatientFileService patientFileService;

    @Autowired
    private com.hms.service.hospital.PatientAccessLogService patientAccessLogService;

    @Autowired
    private com.hms.security.SecurityContextHelper securityHelper;

    @Autowired
    private com.hms.security.FrontDeskAccessGuard frontDeskAccessGuard;

    @Autowired
    private com.hms.repository.HospitalRepository hospitalRepository;

    @Autowired
    private com.hms.service.PdfService pdfService;

    @Autowired
    private com.hms.service.hospital.PatientTimelineService patientTimelineService;

    @Autowired
    private com.hms.service.hospital.privacy.PatientConsentService patientConsentService;

    /**
     * The acknowledgement is a query parameter and not a body field on purpose: the body IS the
     * Patient entity, so a field there would be settable by any caller and would turn the
     * shared-phone workflow into an opt-out. Both roles that may register a patient may also
     * acknowledge a shared number — they are the people standing in front of the family.
     *
     * <p>A doctor may always register a patient, whatever the hospital's reception mode: a
     * walk-in seen by the doctor must be registrable so their OPD visit can be opened. The
     * duplicate-phone check above still applies. Editing an existing patient's details remains
     * front-desk work, gated by {@link FrontDeskAccessGuard} on the update below.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'RECEPTIONIST', 'DOCTOR')")
    public ResponseEntity<?> addPatient(@Valid @RequestBody com.hms.dto.PatientRequest patient,
            @RequestParam(name = "acknowledgeDuplicatePhone", defaultValue = "false")
            boolean acknowledgeDuplicatePhone) {
        // Privacy consent (DPDP): checked before the patient exists, so a bad choice never leaves a
        // patient behind without a record; recorded right after the insert.
        com.hms.service.hospital.privacy.ConsentChoice consent =
                patientConsentService.validateForRegistration(patient.getPrivacyConsent(), patient.getDateOfBirth());
        Patient createdPatient = patientService.addPatient(patient.toEntity(), acknowledgeDuplicatePhone);
        patientConsentService.recordAtRegistration(createdPatient, consent);
        return ResponseEntity.ok(createdPatient);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'RECEPTIONIST', 'DOCTOR')")
    public ResponseEntity<?> updatePatient(@PathVariable("id") String idOrPublicId,
            @Valid @RequestBody com.hms.dto.PatientRequest patient,
            @RequestParam(name = "acknowledgeDuplicatePhone", defaultValue = "false")
            boolean acknowledgeDuplicatePhone) {
        frontDeskAccessGuard.require();
        // The numeric id or the public id, like GET /{id}: both are scoped to the caller's hospital.
        Long id = idOrPublicId.chars().allMatch(Character::isDigit)
                ? Long.valueOf(idOrPublicId)
                : patientService.getPatientByPublicId(idOrPublicId).getId();
        Patient updatedPatient = patientService.updatePatient(id, patient.toEntity(),
                acknowledgeDuplicatePhone);
        return ResponseEntity.ok(updatedPatient);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR', 'RECEPTIONIST')")
    public ResponseEntity<?> getAllPatients(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String view,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (search != null && !search.trim().isEmpty()) {
            return ResponseEntity.ok(patientService.searchPatients(search));
        }
        Pageable pageable = PageRequest.of(page, com.hms.util.Pages.cap(size));
        return ResponseEntity.ok(patientService.getAllPatients(null, view, date, pageable));
    }

    @PatientRecordAccess(kind = PatientRecordAccess.Kind.PATIENT, action = PatientRecordAccess.Action.VIEW, label = "PATIENT_DETAILS")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR', 'RECEPTIONIST')")
    public ResponseEntity<?> getPatientById(@PathVariable String id) {
        Patient patient = patientService.getPatientByPublicId(id);
        return ResponseEntity.ok(patient);
    }

    /**
     * CLIN-P1: the patient's clinical timeline -- OPD/IPD/Nursing/OT/Recovery events in one
     * chronological read model, aggregated from the entities that already own each fact.
     * Clinical detail (diagnoses, medications, nursing notes), so scoped to the clinical roles
     * rather than the wider set PatientController otherwise uses.
     */
    @PatientRecordAccess(kind = PatientRecordAccess.Kind.PATIENT, action = PatientRecordAccess.Action.VIEW, label = "CLINICAL_TIMELINE")
    @GetMapping("/{id}/timeline")
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR', 'NURSE', 'NURSE_INCHARGE')")
    public ResponseEntity<?> getPatientTimeline(@PathVariable String id) {
        // Nurses only for a patient currently in their care; admin also for a deleted patient.
        Patient patient = patientFileService.requireViewable(id);
        return ResponseEntity.ok(patientTimelineService.forPatient(patient.getId()));
    }

    /**
     * The Patient File: every OPD visit, IPD stay, ICU stay, surgery, bill and document of one
     * patient — current and finished — in one read. Read-only. Reception gets no clinical detail;
     * nurses only patients in their care; bills follow the Billing Handler setting.
     */
    @PatientRecordAccess(kind = PatientRecordAccess.Kind.PATIENT, action = PatientRecordAccess.Action.VIEW, label = "PATIENT_FILE")
    @GetMapping("/{id}/file")
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR', 'RECEPTIONIST', 'NURSE', 'NURSE_INCHARGE')")
    public ResponseEntity<?> getPatientFile(@PathVariable String id) {
        return ResponseEntity.ok(patientFileService.fileFor(id));
    }

    /**
     * Who opened, printed or downloaded this patient's records, newest first. Hospital admin
     * only (also for a deleted patient). Reading the log is not itself logged.
     */
    @GetMapping("/{id}/access-log")
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<?> getPatientAccessLog(@PathVariable String id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        Patient patient = patientFileService.requireViewable(id);
        return ResponseEntity.ok(patientAccessLogService.forPatient(patient.getId(), page, size));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    public ResponseEntity<?> deletePatient(@PathVariable String id, @RequestParam(required = false) String reason) {
        patientService.deletePatient(id, reason);
        return ResponseEntity.ok("Patient deleted successfully");
    }

    @PutMapping("/{publicId}/status")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> updatePatientStatus(
            @PathVariable String publicId,
            @RequestParam String status) {
        try {
            com.hms.entity.PatientStatus patientStatus = com.hms.entity.PatientStatus.valueOf(status.toUpperCase());
            Patient updatedPatient = patientService.updatePatientStatus(publicId, patientStatus);
            return ResponseEntity.ok(updatedPatient);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Invalid status: " + status);
        }
    }

    @PostMapping("/{publicId}/start-consultation")
    @PreAuthorize("hasAnyRole('DOCTOR', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> startConsultation(@PathVariable String publicId) {
        Patient updatedPatient = patientService.startConsultation(publicId);
        return ResponseEntity.ok(updatedPatient);
    }

    @PatientRecordAccess(kind = PatientRecordAccess.Kind.PATIENT, action = PatientRecordAccess.Action.VIEW, label = "CONSULTATION_DETAILS")
    @GetMapping("/{publicId}/consultation-details")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> getPatientConsultationDetails(@PathVariable String publicId) {
        java.util.Map<String, Object> details = patientService.getPatientConsultationDetails(publicId);
        return ResponseEntity.ok(details);
    }

    @GetMapping("/{publicId}/latest-prescription")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> getLatestPrescription(@PathVariable String publicId) {
        return ResponseEntity.ok(patientService.getLatestPrescription(publicId));
    }

    @PatientRecordAccess(kind = PatientRecordAccess.Kind.OPD, action = PatientRecordAccess.Action.PRINT, label = "OPD_MEDICINES")
    @GetMapping("/opd/{opdId}/medicines/pdf")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> getOpdMedicinesPdf(@PathVariable Long opdId) {
        java.io.ByteArrayInputStream pdf = patientService.getOpdMedicinesPdf(opdId);
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("Content-Disposition", "inline; filename=opd_medicines_" + opdId + ".pdf");
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(new org.springframework.core.io.InputStreamResource(pdf));
    }

    @PatientRecordAccess(kind = PatientRecordAccess.Kind.ADMISSION, action = PatientRecordAccess.Action.PRINT, label = "IPD_MEDICINES")
    @GetMapping("/ipd/{ipdId}/medicines/pdf")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> getIpdMedicinesPdf(@PathVariable Long ipdId) {
        java.io.ByteArrayInputStream pdf = patientService.getIpdMedicinesPdf(ipdId);
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("Content-Disposition", "inline; filename=ipd_medicines_" + ipdId + ".pdf");
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(new org.springframework.core.io.InputStreamResource(pdf));
    }

    @PatientRecordAccess(kind = PatientRecordAccess.Kind.ADMISSION, action = PatientRecordAccess.Action.PRINT, label = "IPD_PRESCRIPTION")
    @GetMapping("/ipd/{ipdId}/prescription/pdf")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'HOSPITAL_ADMIN')")
    public ResponseEntity<?> getIpdPrescriptionPdf(@PathVariable Long ipdId) {
        java.io.ByteArrayInputStream pdf = patientService.getIpdPrescriptionPdf(ipdId);
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("Content-Disposition", "inline; filename=ipd_prescription_" + ipdId + ".pdf");
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(new org.springframework.core.io.InputStreamResource(pdf));
    }

    @GetMapping("/report/pdf")
    @PreAuthorize("hasAnyRole('HOSPITAL_ADMIN', 'DOCTOR', 'RECEPTIONIST')")
    public ResponseEntity<?> downloadPatientsReportPdf(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate date) {
        Long hospitalId = securityHelper.getCurrentHospitalId();
        if (hospitalId == null) {
            throw new com.hms.exception.UnauthorizedException("Hospital context not found");
        }

        // Fetch patients without pagination (up to 1000)
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 1000);
        java.util.List<Patient> patients = patientService.getAllPatients(null, null, date, pageable).getContent();

        com.hms.entity.Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new ResourceNotFoundException("Hospital not found"));

        java.io.ByteArrayInputStream pdfStream = pdfService.generatePatientsReportPdf(hospital, date, patients);
        org.springframework.core.io.InputStreamResource resource = new org.springframework.core.io.InputStreamResource(pdfStream);

        String filename = "Patients_Report_" + (date != null ? date.toString() : "AllTime") + ".pdf";
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(resource);
    }
}

