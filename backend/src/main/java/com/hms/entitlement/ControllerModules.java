package com.hms.entitlement;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Which module each controller belongs to.
 *
 * <p>The point of writing this down is the fence around it: {@code EntitlementRegistryArchTest}
 * fails if a controller exists that is not listed here. A developer adding a controller has to say
 * which capability it is part of, and that is a deliberate edit rather than an omission — which is
 * how the current gaps arose. Eight of nine OT controllers are module-gated and the ninth is not;
 * OPD's visit endpoints reach three facility types while its vitals settings reach two. Nobody
 * decided either of those.
 *
 * <p><b>Read at runtime</b> by {@code FacilityAccessAspect}: for a clinic or a standalone pharmacy,
 * a controller whose module that facility type cannot buy is refused. A controller missing from
 * this map is therefore open to every facility type, which is why the test insists on it.
 */
public final class ControllerModules {

    private ControllerModules() {
    }

    private static final Map<String, String> BY_CONTROLLER = new LinkedHashMap<>();

    private static void put(String module, String... controllers) {
        for (String c : controllers) {
            BY_CONTROLLER.put(c, module);
        }
    }

    static {
        // CORE — every tenant, no plan grants it.
        put(EntitlementRegistry.CORE,
                "PatientController", "DoctorController", "ReceptionistController",
                "HospitalAuthController", "HospitalAuditController", "HospitalTicketController",
                "FaqController", "ConsultationNotePresetController", "PrescriptionPresetController",
                "ConsultationStatementController",
                // The admin's own front page. Its optional analytics are gated block by block
                // inside the response, so the endpoint itself belongs to every hospital.
                "HospitalDashboardController",
                // Documents a patient brings belong to the patient, not to any module.
                "PatientDocumentController",
                // Bulk registration of a hospital's existing patients: the same CORE capability as
                // registering them one at a time.
                "PatientImportController",
                // Legal documents every staff login accepts (Terms, DPA, Privacy Policy): no plan
                // grants or withholds them.
                "LegalAcceptanceController",
                // Patient privacy notice and consent: every facility that registers patients owes
                // them a notice, whatever its plan.
                "PatientPrivacyController",
                // Patients' rights requests and grievances (DPDP): owed by every facility.
                "PrivacyRequestController",
                // The facility's own breach register and AxonX's security notices (DPDP).
                "HospitalIncidentController",
                // Tenant plumbing every account needs: its setup checklist, sidebar layout, whether
                // the account may write (demo/expiry), and in-app help progress.
                "SetupStatusController", "SidebarSettingsController", "TenantAccessController",
                "HelpProgressController");

        put(EntitlementRegistry.OPD, "OpdController", "VitalSettingsController", "OpdLabOrderController",
                // Follow-ups are the tail of an OPD consultation, so they follow OPD.
                "FollowUpController");
        put(EntitlementRegistry.APPOINTMENTS, "AppointmentController");

        // IPD carries wards and beds; admission forms are an inpatient record.
        put(EntitlementRegistry.IPD, "IpdAdmissionController", "IpdCareController", "IpdBillingController",
                "IpdInsuranceController", "BedReservationController");
        put(EntitlementRegistry.WARDS, "WardController");
        put(EntitlementRegistry.BEDS, "BedController");

        // Admission-scoped clinical records. Granted by IPD, authored under NURSING.
        put(EntitlementRegistry.CLINICAL_RECORDS,
                "VitalsController", "NursingNoteController", "SugarChartController",
                "InitialAssessmentController", "VulnerabilityAssessmentController",
                "MedicationAdminController", "AdmissionFormController", "FormAccessController");

        put(EntitlementRegistry.NURSING,
                "NurseController", "NurseInchargeController", "NurseAssignmentController",
                "NurseAttendanceController", "NurseScheduleController", "NurseCoverageController",
                "NurseWorkspaceController", "ManualTaskController", "TimeSlotController",
                "HospitalCalendarController", "NotificationController", "NurseWorklistController");

        put(EntitlementRegistry.OT,
                "SurgeryController", "SurgeryFormController", "SurgeryTeamController",
                "SurgeryExecutionController", "RecoveryController", "OtRoomController",
                "OtPolicyController", "OtPermissionController", "OtInchargeController",
                "RecoveryBayController", "RecoveryBoardController");

        // Critical care. Hospital-only and never aliased to /clinic or /pharmacy. ICU clinical
        // records sit here rather than under CLINICAL_RECORDS: ICU is separately sellable, so a
        // hospital with IPD but without ICU must not reach them through ordinary record access.
        put(EntitlementRegistry.ICU, "IcuDashboardController", "IcuStayController",
                "IcuIoController", "IcuInfusionController", "IcuVentilatorController",
                "IcuVentilatorParameterController", "IcuSeverityScoreController",
                "IcuScoreTypeSettingController", "IcuAlertThresholdController", "IcuWardController", "IcuCleaningController");

        put(EntitlementRegistry.BILLING,
                "BillingController", "HospitalFeeController", "HospitalServiceController");

        put(EntitlementRegistry.PHARMACY,
                "PharmacyController", "PharmacySaleController", "PurchaseController",
                "InventoryController", "MedicineMasterController", "SupplierController",
                "ManufacturerController", "MedicineCategoryController", "PharmacyReportsController",
                "PharmacistController");
        put(EntitlementRegistry.PHARMACY_BRANCH, "PharmacyBranchController");

        put(EntitlementRegistry.MEDICAL_INVENTORY, "MedicineController");
        put(EntitlementRegistry.HOSPITAL_INVENTORY, "HospitalInventoryController");
        put(EntitlementRegistry.REPORTS, "HospitalStatsController");
    }

    /**
     * Controllers that are outside tenant entitlement entirely: the platform tier answers to
     * SUPER_ADMIN, and the health check answers to nobody.
     */
    public static final Set<String> NOT_TENANT_SCOPED = Set.of(
            "PlatformAuthController", "PlatformHospitalController", "PlatformPlanController",
            "PlatformUserController", "PlatformTicketController", "PlatformFaqController",
            "PlatformMedicineController", "PlatformInventoryItemController", "PlatformAuditController",
            "PlatformStatementController", "PlatformHelpInsightsController", "PlatformSubscriptionController",
            "PlatformLegalController", "PlatformIncidentController", "PlatformDataExportController",
            "PlatformBackupController", "HealthController", "PublicLegalController");

    /** The module this controller belongs to, or null if it has not been declared. */
    public static String moduleOf(String controllerSimpleName) {
        return BY_CONTROLLER.get(controllerSimpleName);
    }

    public static Map<String, String> all() {
        return Map.copyOf(BY_CONTROLLER);
    }
}
