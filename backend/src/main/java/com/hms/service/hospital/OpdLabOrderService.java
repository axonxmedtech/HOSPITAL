package com.hms.service.hospital;

import com.hms.entity.Doctor;
import com.hms.entity.LabOrder;
import com.hms.entity.MedicalRecord;
import com.hms.entity.Patient;
import com.hms.exception.ResourceNotFoundException;
import com.hms.exception.UnauthorizedException;
import com.hms.repository.DoctorRepository;
import com.hms.repository.LabOrderRepository;
import com.hms.repository.MedicalRecordRepository;
import com.hms.repository.PatientRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.util.Pages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lab tests a doctor advised at an OPD consultation (DoctorService creates them): the desk or the
 * doctor records the result when the report comes back, or the doctor cancels a test. Inpatient
 * investigations are IpdInvestigationService; both share LabResults so the rules are the same.
 *
 * <p>A doctor works with the tests from their own consultations; admin and reception see the
 * whole hospital. A corrected result keeps the old text in the audit log.
 */
@Service
public class OpdLabOrderService {

    private static final Logger logger = LoggerFactory.getLogger(OpdLabOrderService.class);
    private static final String ROLE_DOCTOR = "DOCTOR";

    static final Map<String, List<String>> VIEWS = Map.of(
            "PENDING", List.of(LabResults.ORDERED, LabResults.SAMPLE_COLLECTED),
            "COMPLETED", List.of(LabResults.COMPLETED),
            "CANCELLED", List.of(LabResults.CANCELLED),
            "ALL", List.of(LabResults.ORDERED, LabResults.SAMPLE_COLLECTED, LabResults.COMPLETED, LabResults.CANCELLED));

    private final LabOrderRepository labOrders;
    private final MedicalRecordRepository medicalRecords;
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final SecurityContextHelper securityHelper;
    private final AuditLogService auditLogService;

    public OpdLabOrderService(LabOrderRepository labOrders, MedicalRecordRepository medicalRecords,
                              PatientRepository patients, DoctorRepository doctors,
                              SecurityContextHelper securityHelper, AuditLogService auditLogService) {
        this.labOrders = labOrders;
        this.medicalRecords = medicalRecords;
        this.patients = patients;
        this.doctors = doctors;
        this.securityHelper = securityHelper;
        this.auditLogService = auditLogService;
    }

    /** OPD lab orders, newest first; view = PENDING / COMPLETED / CANCELLED / ALL. */
    @Transactional(readOnly = true)
    public Map<String, Object> list(String view, LocalDate from, LocalDate to, String search, int page, int size) {
        Long hospitalId = hospitalId();
        String v = view == null || view.isBlank() ? "PENDING" : view.trim().toUpperCase(Locale.ROOT);
        List<String> statuses = VIEWS.get(v);
        if (statuses == null) {
            throw new IllegalArgumentException("Unknown view: " + view + " (use PENDING, COMPLETED, CANCELLED or ALL)");
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("The end date is before the start date");
        }
        String q = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        Page<LabOrder> p = labOrders.searchOpd(hospitalId, statuses, currentDoctorScope(hospitalId),
                from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay(),
                q, PageRequest.of(Math.max(page, 0), Math.max(Pages.cap(size), 1),
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows(hospitalId, p.getContent()));
        out.put("totalElements", p.getTotalElements());
        out.put("totalPages", p.getTotalPages());
        out.put("number", p.getNumber());
        return out;
    }

    /** Records (or corrects) the result. Refused for a cancelled test. */
    @Transactional
    public Map<String, Object> recordResult(String publicId, String result) {
        LabOrder o = find(publicId);
        assertDoctorOwns(o);
        String text = LabResults.checkedResult(o, result);
        String previous = o.getResultText();
        o.setResultText(text);
        o.setResultAt(LocalDateTime.now(ZoneId.systemDefault()));
        o.setResultBy(actor());
        o.setStatus(LabResults.COMPLETED);
        LabOrder saved = labOrders.save(o);
        audit(previous == null ? "OPD_LAB_RESULT" : "OPD_LAB_RESULT_CORRECTED", saved,
                saved.getTestName() + (previous == null ? "" : " (was: " + LabResults.abbreviate(previous) + ")"));
        return LabResults.view(saved);
    }

    /** Cancels a test that has no result yet. Doctor or admin only. */
    @Transactional
    public Map<String, Object> cancel(String publicId, String reason) {
        String role = securityHelper.getCurrentUserRole();
        if (!ROLE_DOCTOR.equals(role) && !"HOSPITAL_ADMIN".equals(role)) {
            throw new AccessDeniedException("Only the doctor can cancel a test");
        }
        LabOrder o = find(publicId);
        assertDoctorOwns(o);
        String why = LabResults.checkedCancelReason(o, reason);
        o.setStatus(LabResults.CANCELLED);
        o.setCancelReason(why);
        o.setCancelledAt(LocalDateTime.now(ZoneId.systemDefault()));
        LabOrder saved = labOrders.save(o);
        audit("OPD_LAB_CANCELLED", saved, saved.getTestName() + ": " + why);
        return LabResults.view(saved);
    }

    // --- helpers ---

    private List<Map<String, Object>> rows(Long hospitalId, List<LabOrder> page) {
        Set<Long> patientIds = new HashSet<>();
        Set<Long> recordIds = new HashSet<>();
        for (LabOrder o : page) {
            if (o.getPatientId() != null) patientIds.add(o.getPatientId());
            if (o.getMedicalRecordId() != null) recordIds.add(o.getMedicalRecordId());
        }
        Map<Long, Patient> patientById = patientIds.isEmpty() ? Map.of()
                : patients.findByHospitalIdAndIdIn(hospitalId, patientIds).stream()
                        .collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, MedicalRecord> recordById = recordIds.isEmpty() ? Map.of()
                : medicalRecords.findByHospitalIdAndIdIn(hospitalId, recordIds).stream()
                        .collect(Collectors.toMap(MedicalRecord::getId, Function.identity()));
        Set<Long> doctorIds = recordById.values().stream().map(MedicalRecord::getDoctorId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Doctor> doctorById = doctorIds.isEmpty() ? Map.of()
                : doctors.findByHospitalIdAndIdIn(hospitalId, doctorIds).stream()
                        .collect(Collectors.toMap(Doctor::getId, Function.identity()));

        List<Map<String, Object>> out = new ArrayList<>();
        for (LabOrder o : page) {
            Map<String, Object> m = LabResults.view(o);
            Patient p = patientById.get(o.getPatientId());
            if (p != null) {
                Map<String, Object> pm = new LinkedHashMap<>();
                pm.put("publicId", p.getPublicId());
                pm.put("name", p.getName());
                pm.put("phone", p.getPhone());
                pm.put("customId", p.getCustomId());
                m.put("patient", pm);
            }
            MedicalRecord r = recordById.get(o.getMedicalRecordId());
            Doctor d = r == null ? null : doctorById.get(r.getDoctorId());
            m.put("doctorName", d == null ? null : d.getName());
            m.put("opdId", o.getOpdId());
            out.add(m);
        }
        return out;
    }

    private LabOrder find(String publicId) {
        LabOrder o = labOrders.findByPublicIdAndHospitalId(publicId, hospitalId())
                .orElseThrow(() -> new ResourceNotFoundException("Lab test not found"));
        // Inpatient investigations are handled on the IPD case, not here.
        if (o.getIpdAdmissionId() != null) throw new ResourceNotFoundException("Lab test not found");
        return o;
    }

    /** A doctor may act only on tests from their own consultations. */
    private void assertDoctorOwns(LabOrder o) {
        Long doctorId = currentDoctorScope(o.getHospitalId());
        if (doctorId == null) return;
        Long owner = o.getMedicalRecordId() == null ? null
                : medicalRecords.findByHospitalIdAndIdIn(o.getHospitalId(), List.of(o.getMedicalRecordId())).stream()
                        .findFirst().map(MedicalRecord::getDoctorId).orElse(null);
        if (!doctorId.equals(owner)) {
            throw new AccessDeniedException("This test was ordered by another doctor");
        }
    }

    /** A doctor sees their own consultations' tests; everyone else the whole hospital (null). */
    private Long currentDoctorScope(Long hospitalId) {
        if (!ROLE_DOCTOR.equals(securityHelper.getCurrentUserRole())) return null;
        return doctors.findByEmailAndHospitalId(securityHelper.getCurrentUserEmail(), hospitalId)
                .map(Doctor::getId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found for current user"));
    }

    private Long hospitalId() {
        Long h = securityHelper.getCurrentHospitalId();
        if (h == null) throw new UnauthorizedException("Hospital ID not found in context");
        return h;
    }

    private String actor() {
        // Same "ROLE (email)" form as IpdCareAccess.actor(), so both lab lists read alike.
        return securityHelper.getCurrentUserRole() + " (" + securityHelper.getCurrentUserEmail() + ")";
    }

    private void audit(String action, LabOrder o, String details) {
        try {
            auditLogService.logAction(action, details, securityHelper.getCurrentUserEmail(), o.getHospitalId(),
                    "LAB_ORDER", o.getPublicId(), null);
        } catch (Exception e) {
            logger.warn("Failed to audit {}", action, e);
        }
    }
}
