import apiClient from './apiService';

/**
 * Hospital Service - API calls for hospital-related operations
 *
 * This service handles API calls for:
 * - Patients
 * - Doctors
 * - Appointments
 * - Billing
 *
 * All requests automatically include JWT token via apiClient interceptor.
 *
 * @author HMS Team
 * @version Phase-1
 */

const hospitalService = {
  // ========== Dashboard APIs ==========

  /**
   * Hospital Admin operational overview.
   *
   * The range is sent as an enum name and never as dates. The business day is the hospital's,
   * not the browser's: a client that computed "today" would answer in its own timezone and be a
   * day out between midnight and 05:30 IST. The server owns the boundaries.
   *
   * The response omits any block the tenant's plan does not include, which is what the UI reads
   * to decide what to render — an absent block is not the same fact as a zero.
   *
   * @param {'TODAY'|'LAST_7_DAYS'|'LAST_30_DAYS'} range
   */
  getDashboardOverview: async (range = 'TODAY') => {
    const response = await apiClient.get(`/hospital/dashboard/overview?range=${range}`);
    return response.data;
  },

  // ========== Patient APIs ==========

  getPatients: async (search, page = 0, size = 10, date = '', view = '') => {
    let query = `?page=${page}&size=${size}`;
    if (search) query += `&search=${encodeURIComponent(search)}`;
    if (view) query += `&view=${view}`;
    if (date) query += `&date=${date}`;
    const response = await apiClient.get(`/hospital/patients${query}`);
    return response.data; // Now returns { content: [...], totalElements: ..., totalPages: ... }
  },

  /**
   * Add a new patient
   *
   * `acknowledgeDuplicatePhone` travels as a query parameter rather than a body field because
   * the body is the patient record itself: a field there would be settable by anything that can
   * post a patient, turning the shared-phone confirmation into an opt-out. Pass it only after a
   * human has seen the conflicting patients and chosen "Register Different Patient".
   */
  addPatient: async (patientData, { acknowledgeDuplicatePhone = false } = {}) => {
    const response = await apiClient.post('/hospital/patients', patientData, {
      params: acknowledgeDuplicatePhone ? { acknowledgeDuplicatePhone: true } : undefined,
    });
    return response.data;
  },

  /**
   * Update existing patient
   */
  updatePatient: async (id, patientData, { acknowledgeDuplicatePhone = false } = {}) => {
    const response = await apiClient.put(`/hospital/patients/${id}`, patientData, {
      params: acknowledgeDuplicatePhone ? { acknowledgeDuplicatePhone: true } : undefined,
    });
    return response.data;
  },

  /**
   * Get patient by ID
   */
  getPatientById: async (id) => {
    const response = await apiClient.get(`/hospital/patients/${id}`);
    return response.data;
  },

  /**
   * Delete patient
   */
  deletePatient: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/patients/${id}${query}`);
    return response.data;
  },

  /**
   * Update patient status
   */
  updatePatientStatus: async (patientId, status) => {
    const response = await apiClient.put(`/hospital/patients/${patientId}/status?status=${status}`);
    return response.data;
  },

  /**
   * Start consultation for a patient
   */
  startConsultation: async (patientId) => {
    const response = await apiClient.post(`/hospital/patients/${patientId}/start-consultation`);
    return response.data;
  },

  /**
   * Get complete patient consultation details
   * Includes demographics, medical history, and current visit info
   */
  getPatientConsultationDetails: async (patientId) => {
    const response = await apiClient.get(`/hospital/patients/${patientId}/consultation-details`);
    return response.data;
  },

  /**
   * Get latest consultation details (Prescription view)
   */
  getLatestPrescription: async (patientId) => {
    const response = await apiClient.get(`/hospital/patients/${patientId}/latest-prescription`);
    return response.data;
  },

  // ========== Doctor APIs ==========

  /**
   * Get all doctors for the current hospital
   * Supports optional search query
   */
  getDoctors: async (search, page = 0, size = 10) => {
    const query = search
      ? `?search=${search}&page=${page}&size=${size}`
      : `?page=${page}&size=${size}`;
    const response = await apiClient.get(`/hospital/doctors${query}`);
    return response.data; // Now returns { content: [...], totalElements: ..., totalPages: ... }
  },

  /**
   * Add a new doctor
   */
  addDoctor: async (doctorData) => {
    const response = await apiClient.post('/hospital/doctors', doctorData);
    return response.data;
  },

  /**
   * Update existing doctor
   */
  updateDoctor: async (id, doctorData) => {
    const response = await apiClient.put(`/hospital/doctors/${id}`, doctorData);
    return response.data;
  },

  /**
   * Get doctor by ID
   */
  getDoctorById: async (id) => {
    const response = await apiClient.get(`/hospital/doctors/${id}`);
    return response.data;
  },

  /**
   * Delete doctor
   */
  deleteDoctor: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/doctors/${id}${query}`);
    return response.data;
  },

  /**
   * Get deleted doctors for current hospital
   */
  getDeletedDoctors: async () => {
    const response = await apiClient.get('/hospital/doctors/deleted');
    return response.data;
  },

  /**
   * Restore doctor
   */
  restoreDoctor: async (id) => {
    const response = await apiClient.post(`/hospital/doctors/${id}/restore`);
    return response.data;
  },

  /**
   * Reset doctor password
   */
  resetDoctorPassword: async (id, newPassword) => {
    const response = await apiClient.post(`/hospital/doctors/${id}/reset-password`, {
      newPassword,
    });
    return response.data;
  },

  // ========== Receptionist APIs ==========

  /**
   * Get all receptionists for the current hospital
   */
  getReceptionists: async (search, page = 0, size = 10) => {
    const query = search
      ? `?search=${search}&page=${page}&size=${size}`
      : `?page=${page}&size=${size}`;
    const response = await apiClient.get(`/hospital/receptionists${query}`);
    return response.data; // Now returns { content: [...], totalElements: ..., totalPages: ... }
  },

  /**
   * Add a new receptionist
   */
  addReceptionist: async (receptionistData) => {
    const response = await apiClient.post('/hospital/receptionists', receptionistData);
    return response.data;
  },

  /**
   * Delete receptionist
   */
  deleteReceptionist: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/receptionists/${id}${query}`);
    return response.data;
  },

  /**
   * Get receptionist by ID
   */
  getReceptionistById: async (id) => {
    const response = await apiClient.get(`/hospital/receptionists/${id}`);
    return response.data;
  },

  /**
   * Update receptionist
   */
  updateReceptionist: async (id, data) => {
    const response = await apiClient.put(`/hospital/receptionists/${id}`, data);
    return response.data;
  },

  /**
   * Reset receptionist password
   */
  resetReceptionistPassword: async (id, newPassword) => {
    const response = await apiClient.post(`/hospital/receptionists/${id}/reset-password`, {
      newPassword,
    });
    return response.data;
  },

  // ========== Nurse APIs (Phase 1 Nurse module — HOSPITAL tenant only) ==========

  /**
   * Get all nurses for the current hospital
   */
  getNurses: async (search, page = 0, size = 10) => {
    const query = search
      ? `?search=${search}&page=${page}&size=${size}`
      : `?page=${page}&size=${size}`;
    const response = await apiClient.get(`/hospital/nurses${query}`);
    return response.data;
  },

  /**
   * Add a new nurse
   */
  addNurse: async (nurseData) => {
    const response = await apiClient.post('/hospital/nurses', nurseData);
    return response.data;
  },

  /**
   * Delete nurse
   */
  deleteNurse: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/nurses/${id}${query}`);
    return response.data;
  },

  /**
   * Get nurse by ID
   */
  getNurseById: async (id) => {
    const response = await apiClient.get(`/hospital/nurses/${id}`);
    return response.data;
  },

  /**
   * Update nurse
   */
  updateNurse: async (id, data) => {
    const response = await apiClient.put(`/hospital/nurses/${id}`, data);
    return response.data;
  },

  /**
   * Reset nurse password
   */
  resetNursePassword: async (id, newPassword) => {
    const response = await apiClient.post(`/hospital/nurses/${id}/reset-password`, { newPassword });
    return response.data;
  },

  /**
   * Promote a nurse to Nurse Incharge.
   */
  promoteNurse: async (id) => (await apiClient.post(`/hospital/nurses/${id}/promote`)).data,

  /**
   * Demote a Nurse Incharge back to a plain nurse.
   */
  demoteNurse: async (id) => (await apiClient.post(`/hospital/nurses/${id}/demote`)).data,

  /**
   * Activate/deactivate a nurse account.
   */
  setNurseActive: async (id, active) =>
    (await apiClient.post(`/hospital/nurses/${id}/active/${active}`)).data,

  /**
   * Set (or clear, when inchargeNurseProfileId is null) the Nurse Incharge for a ward.
   */
  setWardIncharge: async (wardId, inchargeNurseProfileId) =>
    (await apiClient.post('/hospital/nurses/ward-incharge', { wardId, inchargeNurseProfileId }))
      .data,

  // ========== Nurse Assignment APIs (Phase 1 Nurse module) ==========

  /**
   * Overview of active admissions with their currently assigned nurse (or none).
   */
  getNurseAssignmentsOverview: async () => {
    const response = await apiClient.get('/hospital/nurse-assignments/overview');
    return response.data;
  },

  /**
   * Assign a nurse to an IPD admission.
   */
  assignNurse: async ({ ipdAdmissionId, nurseUserId, notes }) => {
    const response = await apiClient.post('/hospital/nurse-assignments', {
      ipdAdmissionId,
      nurseUserId,
      notes,
    });
    return response.data;
  },

  /**
   * Reassign the nurse for an existing assignment.
   */
  reassignNurse: async (assignmentPublicId, { nurseUserId, notes }) => {
    const response = await apiClient.put(
      `/hospital/nurse-assignments/${assignmentPublicId}/reassign`,
      { nurseUserId, notes }
    );
    return response.data;
  },

  /**
   * Unassign (close) an assignment.
   */
  unassignNurse: async (assignmentPublicId) => {
    const response = await apiClient.delete(`/hospital/nurse-assignments/${assignmentPublicId}`);
    return response.data;
  },

  // ========== Nurse Tasks APIs (Phase 1 Nurse module, M7) ==========

  /**
   * Get all nurse tasks for the hospital (admin).
   */
  getNurseTasks: async () => {
    const response = await apiClient.get('/hospital/nurse-tasks');
    return response.data;
  },

  /**
   * Create a new task assigned to a nurse.
   */
  createNurseTask: async (payload) => {
    const response = await apiClient.post('/hospital/nurse-tasks', payload);
    return response.data;
  },

  /**
   * Update/Cancel a task status (admin).
   */
  updateNurseTaskStatus: async (publicId, payload) => {
    const response = await apiClient.put(`/hospital/nurse-tasks/${publicId}/status`, payload);
    return response.data;
  },

  // ========== Pharmacist APIs ==========

  /**
   * Get all pharmacists
   */
  getPharmacists: async (search, page = 0, size = 10) => {
    const query = search
      ? `?search=${search}&page=${page}&size=${size}`
      : `?page=${page}&size=${size}`;
    const response = await apiClient.get(`/hospital/pharmacists${query}`);
    return response.data;
  },

  /**
   * Add a new pharmacist
   */
  addPharmacist: async (data) => {
    const response = await apiClient.post('/hospital/pharmacists', data);
    return response.data;
  },

  /**
   * Delete pharmacist
   */
  deletePharmacist: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/pharmacists/${id}${query}`);
    return response.data;
  },

  /**
   * Get pharmacist by ID
   */
  getPharmacistById: async (id) => {
    const response = await apiClient.get(`/hospital/pharmacists/${id}`);
    return response.data;
  },

  /**
   * Update pharmacist
   */
  updatePharmacist: async (id, data) => {
    const response = await apiClient.put(`/hospital/pharmacists/${id}`, data);
    return response.data;
  },

  /**
   * Reset pharmacist password
   */
  resetPharmacistPassword: async (id, newPassword) => {
    const response = await apiClient.post(`/hospital/pharmacists/${id}/reset-password`, {
      newPassword,
    });
    return response.data;
  },

  /**
   * Get all OT incharges
   */
  getOtIncharges: async (search, page = 0, size = 10) => {
    const query = search
      ? `?search=${search}&page=${page}&size=${size}`
      : `?page=${page}&size=${size}`;
    const response = await apiClient.get(`/hospital/ot-incharges${query}`);
    return response.data;
  },

  /**
   * Add a new OT incharge
   */
  addOtIncharge: async (data) => {
    const response = await apiClient.post('/hospital/ot-incharges', data);
    return response.data;
  },

  /**
   * Delete OT incharge
   */
  deleteOtIncharge: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/ot-incharges/${id}${query}`);
    return response.data;
  },

  /**
   * Get OT incharge by ID
   */
  getOtInchargeById: async (id) => {
    const response = await apiClient.get(`/hospital/ot-incharges/${id}`);
    return response.data;
  },

  /**
   * Update OT incharge
   */
  updateOtIncharge: async (id, data) => {
    const response = await apiClient.put(`/hospital/ot-incharges/${id}`, data);
    return response.data;
  },

  /**
   * Reset OT incharge password
   */
  resetOtInchargePassword: async (id, newPassword) => {
    const response = await apiClient.post(`/hospital/ot-incharges/${id}/reset-password`, {
      newPassword,
    });
    return response.data;
  },

  /**
   * Get pending prescriptions for pharmacy
   */
  getPendingPrescriptions: async () => {
    const response = await apiClient.get('/hospital/pharmacy/prescriptions/pending');
    return response.data;
  },

  /**
   * Get pharmacy inventory
   */
  getInventory: async () => {
    const response = await apiClient.get('/hospital/pharmacy/inventory');
    return response.data;
  },

  /**
   * Dispense medicine against a prescription — the event that takes stock off the shelf.
   *
   * `quantity` is required and is what the pharmacist actually handed over. The server used to
   * decide this itself and always removed exactly one unit, so a five-day course left the shelf
   * and the system recorded a single unit; there is no rule that turns a free-text dosage into a
   * unit count, so the caller states it.
   *
   * `medicineId` is required only for an order written as free text, which carries no inventory
   * link of its own — the pharmacist names the medicine being handed over rather than the server
   * guessing from the prescription's text.
   *
   * `idempotencyKey` should stay the same across retries of one act of dispensing, so a resent
   * request posts stock once.
   */
  /**
   * The facility's own medicines with usable stock, for reconciling a free-text order.
   *
   * Tenant-scoped on the server. Returns candidates, never a single automatic answer — two rows
   * can share a name and choosing between them is the dispensing user's call.
   */
  getDispensableMedicines: async (query = '') => {
    const response = await apiClient.get(
      `/hospital/pharmacy/dispense/medicines${query ? `?query=${encodeURIComponent(query)}` : ''}`
    );
    return response.data;
  },

  dispenseMedicine: async (
    prescriptionId,
    { quantity, medicineId, idempotencyKey, remarks } = {}
  ) => {
    const response = await apiClient.post(`/hospital/pharmacy/dispense/${prescriptionId}`, {
      quantity,
      medicineId,
      idempotencyKey,
      remarks,
    });
    return response.data;
  },

  /**
   * Submit Consultation (Doctor only)
   */
  submitConsultation: async (data) => {
    const response = await apiClient.post('/hospital/doctors/consultation', data);
    return response.data;
  },

  /**
   * Search medicines
   */
  searchMedicines: async (query) => {
    const response = await apiClient.get(`/hospital/medicines/search?query=${query}`);
    return response.data;
  },

  // --- In-Clinic Medicine & Inventory ---
  getCatalogMedicines: async () => {
    const response = await apiClient.get('/hospital/medicines/catalog');
    return response.data;
  },

  getInventoryMedicines: async () => {
    const response = await apiClient.get('/hospital/medicines/inventory');
    return response.data;
  },

  addInventoryMedicine: async (data) => {
    const response = await apiClient.post('/hospital/medicines/inventory', data);
    return response.data;
  },

  updateInventoryMedicine: async (id, data) => {
    const response = await apiClient.put(`/hospital/medicines/inventory/${id}`, data);
    return response.data;
  },

  deleteInventoryMedicine: async (id) => {
    const response = await apiClient.delete(`/hospital/medicines/inventory/${id}`);
    return response.data;
  },

  /**
   * Get Consultation Details (Prescription)
   */
  /**
   * Consultation details for a walk-in OPD case, the counterpart of getConsultationDetails.
   *
   * Reception could previously reach a consultation only through its appointment, so a walk-in
   * visit had no per-case prescription view at all. Same {medicalRecord, prescriptions} shape,
   * same backend repositories — only the key differs.
   */
  getConsultationDetailsByOpd: async (opdId) => {
    const response = await apiClient.get(`/hospital/doctors/consultation/opd/${opdId}`);
    return response.data;
  },

  getConsultationDetails: async (appointmentId) => {
    const response = await apiClient.get(`/hospital/doctors/consultation/${appointmentId}`);
    return response.data;
  },

  /**
   * Download Prescription PDF
   */
  downloadPrescription: async (appointmentId, lang) => {
    const params = lang ? { lang } : {};
    return apiClient
      .get(`/hospital/doctors/prescription/${appointmentId}/pdf`, {
        params,
        responseType: 'blob',
        timeout: 60000,
      })
      .then((response) => response.data);
  },

  // --- Billing ---
  getBills: async (search = '', page = 0, size = 10, status, category, range = {}) => {
    let url = `/hospital/billing?page=${page}&size=${size}`;
    if (search) url += `&search=${encodeURIComponent(search)}`;
    if (status) url += `&status=${encodeURIComponent(status)}`;
    if (category) url += `&category=${encodeURIComponent(category)}`;
    if (range.from) url += `&from=${encodeURIComponent(range.from)}`;
    if (range.to) url += `&to=${encodeURIComponent(range.to)}`;
    const response = await apiClient.get(url);
    return response.data; // Returns Page object with { content: [...], totalElements: ..., totalPages: ... }
  },

  createBill: async (billData) => {
    const response = await apiClient.post('/hospital/billing', billData);
    return response.data;
  },

  updateBillStatus: async (id, status, paymentMethod, paymentReference) => {
    let url = `/hospital/billing/${id}/status?status=${status}`;
    if (paymentMethod) url += `&paymentMethod=${encodeURIComponent(paymentMethod)}`;
    if (paymentReference) url += `&paymentReference=${encodeURIComponent(paymentReference)}`;
    const response = await apiClient.put(url);
    return response.data;
  },

  downloadReceipt: async (id) => {
    const response = await apiClient.get(`/hospital/billing/${id}/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  // ========== Appointment APIs ==========

  /**
   * Get all appointments for the current hospital
   */
  getAppointments: async (searchTerm = '', page = 0, size = 10, view) => {
    let url = `/hospital/appointments?page=${page}&size=${size}`;
    if (searchTerm) url += `&search=${encodeURIComponent(searchTerm)}`;
    if (view) url += `&view=${view}`;
    const response = await apiClient.get(url);
    return response.data; // Now returns { content: [...], totalElements: ..., totalPages: ... }
  },

  /**
   * Create a new appointment
   */
  createAppointment: async (appointmentData, { acknowledgeDuplicatePhone = false } = {}) => {
    const response = await apiClient.post('/hospital/appointments', appointmentData, {
      params: acknowledgeDuplicatePhone ? { acknowledgeDuplicatePhone: true } : undefined,
    });
    return response.data;
  },

  // ========== OPD / Case APIs ==========

  /**
   * Create an OPD (case) record. Expects CreateOpdRequest payload.
   */
  createOpd: async (opdData) => {
    const response = await apiClient.post('/hospital/opd', opdData);
    return response.data;
  },

  /**
   * Get queue entries for a doctor (today)
   */
  getDoctorQueue: async (doctorId) => {
    // If doctorId is provided, use explicit endpoint (receptionist view)
    if (doctorId) {
      const response = await apiClient.get(`/hospital/opd/queue/doctor/${doctorId}`);
      return response.data;
    }
    // Otherwise use authenticated doctor's queue
    const response = await apiClient.get(`/hospital/opd/queue/my`);
    return response.data;
  },

  /**
   * Get paginated OPD / cases (Receptionist view)
   */
  // Pending IPD requests are counted by the server. The dashboard used to page 1000 OPDs and
  // filter them in the browser, which lost every request past that page.
  getPendingIpdRequestCount: async () => {
    const response = await apiClient.get('/hospital/opd/ipd-requests/count');
    return response.data?.count ?? 0;
  },

  getPendingIpdRequests: async (page = 0, size = 10) => {
    const response = await apiClient.get(`/hospital/opd/ipd-requests?page=${page}&size=${size}`);
    return response.data;
  },

  /** Cancel a visit the doctor has not seen yet (left without being seen, duplicate, wrong doctor). */
  cancelOpd: async (opdId, reason, refundMode) => {
    const response = await apiClient.post(`/hospital/opd/${opdId}/cancel`, { reason, refundMode });
    return response.data;
  },

  /** Move a waiting patient to another doctor's queue. */
  changeOpdDoctor: async (opdId, doctorId) => {
    const response = await apiClient.put(`/hospital/opd/${opdId}/doctor`, { doctorId });
    return response.data;
  },

  /** Hand an admitted patient over to another doctor. */
  changeIpdDoctor: async (ipdId, doctorId) => {
    const response = await apiClient.put(`/hospital/ipd/${ipdId}/change-doctor`, { doctorId });
    return response.data;
  },

  /** What a new hospital still has to set up (admin only). */
  getSetupStatus: async () => {
    const response = await apiClient.get('/hospital/setup-status');
    return response.data;
  },

  getOpds: async (search = '', page = 0, size = 10, date = '', status = '') => {
    let url = `/hospital/opd?page=${page}&size=${size}`;
    if (search) url += `&search=${encodeURIComponent(search)}`;
    if (date) url += `&date=${encodeURIComponent(date)}`;
    if (status) url += `&status=${encodeURIComponent(status)}`;
    const response = await apiClient.get(url);
    return response.data;
  },

  downloadCasePaper: async (opdId, lang) => {
    const params = lang ? { lang } : {};
    const response = await apiClient.get(`/hospital/opd/${opdId}/pdf`, {
      params,
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  downloadPrescriptionByOpd: async (opdId, lang) => {
    const params = lang ? { lang } : {};
    const response = await apiClient.get(`/hospital/doctors/prescription/opd/${opdId}/pdf`, {
      params,
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },
  createIpdAdmission: async (payload) => {
    const response = await apiClient.post('/hospital/ipd/admit', payload);
    return response.data;
  },
  getIpdAdmissions: async (page = 0, size = 10, search = '') => {
    const response = await apiClient.get('/hospital/ipd', { params: { page, size, search } });
    return response.data;
  },
  getMyIpdAdmissions: async () => {
    const response = await apiClient.get('/hospital/ipd/my');
    return response.data;
  },
  getAdmittedIpdAdmissions: async () => {
    const response = await apiClient.get('/hospital/ipd/admissions');
    return response.data; // returns array of DTOs
  },
  getIpdDetails: async (id) => {
    const response = await apiClient.get(`/hospital/ipd/${id}`, { timeout: 30000 });
    return response.data;
  },
  planDischarge: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/plan-discharge`, payload);
    return response.data;
  },
  /** body: { dischargeType: NORMAL|LAMA|REFERRED|EXPIRED|ABSCONDED, dischargeNote } */
  confirmDischarge: async (id, body = {}) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/confirm-discharge`, body);
    return response.data;
  },
  /** Insurance / TPA claims of an admission (latest first), each with its timeline. */
  getIpdClaims: async (id) => {
    const response = await apiClient.get(`/hospital/ipd/${id}/insurance`);
    return response.data;
  },
  openIpdClaim: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/insurance`, payload);
    return response.data;
  },
  updateIpdClaim: async (publicId, payload) => {
    const response = await apiClient.put(`/hospital/ipd/insurance/${publicId}`, payload);
    return response.data;
  },
  /** payload: { status, amount?, claimNumber?, note? } */
  stepIpdClaim: async (publicId, payload) => {
    const response = await apiClient.post(`/hospital/ipd/insurance/${publicId}/step`, payload);
    return response.data;
  },
  /** payload: { amount, deduction?, deductionReason?, reference? } */
  settleIpdClaim: async (publicId, payload) => {
    const response = await apiClient.post(`/hospital/ipd/insurance/${publicId}/settle`, payload);
    return response.data;
  },
  getOpenClaims: async () => {
    const response = await apiClient.get('/hospital/ipd/insurance/open');
    return response.data;
  },
  /** The doctor's rounds on an admission, one timeline (newest first). Nurses may read it too. */
  getIpdRounds: async (id) => {
    const response = await apiClient.get(`/hospital/ipd/${id}/rounds`);
    return response.data;
  },
  getIpdInvestigations: async (id) => {
    const response = await apiClient.get(`/hospital/ipd/${id}/investigations`);
    return response.data;
  },
  /** payload: { tests: ['CBC', 'LFT'], priority: 'ROUTINE' | 'URGENT', notes } */
  orderIpdInvestigations: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/investigations`, payload);
    return response.data;
  },
  markInvestigationSample: async (publicId) => {
    const response = await apiClient.post(`/hospital/ipd/investigations/${publicId}/sample`, {});
    return response.data;
  },
  recordInvestigationResult: async (publicId, result) => {
    const response = await apiClient.post(`/hospital/ipd/investigations/${publicId}/result`, {
      result,
    });
    return response.data;
  },
  /** OPD lab tests (advised at a consultation): record or correct the result. */
  recordOpdLabResult: async (publicId, result) => {
    const response = await apiClient.post(`/hospital/lab-orders/${publicId}/result`, { result });
    return response.data;
  },
  cancelOpdLabOrder: async (publicId, reason) => {
    const response = await apiClient.post(`/hospital/lab-orders/${publicId}/cancel`, { reason });
    return response.data;
  },
  cancelInvestigation: async (publicId, reason) => {
    const response = await apiClient.post(`/hospital/ipd/investigations/${publicId}/cancel`, {
      reason,
    });
    return response.data;
  },
  /** Diet orders of an admission, current first. */
  getIpdDiet: async (id) => {
    const response = await apiClient.get(`/hospital/ipd/${id}/diet`);
    return response.data;
  },
  setIpdDiet: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/diet`, payload);
    return response.data;
  },
  downloadDietSheet: async (wardId) => {
    const response = await apiClient.get('/hospital/ipd/diet-sheet/pdf', {
      params: wardId ? { wardId } : {},
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },
  /** IPD billing rules: bedChargeRule (CALENDAR_DAY | HOURS_24), graceHours, minAdvance, doctorVisitFee. */
  getIpdBillingSettings: async () => {
    const response = await apiClient.get('/hospital/settings/ipd-billing');
    return response.data;
  },
  updateIpdBillingSettings: async (payload) => {
    const response = await apiClient.put('/hospital/settings/ipd-billing', payload);
    return response.data;
  },
  /** Active IPD packages; all=true also lists retired ones (admin settings). */
  getIpdPackages: async (all = false) => {
    const response = await apiClient.get('/hospital/ipd/packages', { params: { all } });
    return response.data;
  },
  createIpdPackage: async (payload) => {
    const response = await apiClient.post('/hospital/ipd/packages', payload);
    return response.data;
  },
  updateIpdPackage: async (packageId, payload) => {
    const response = await apiClient.put(`/hospital/ipd/packages/${packageId}`, payload);
    return response.data;
  },
  applyIpdPackage: async (id, packageId) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/package`, { packageId });
    return response.data;
  },
  removeIpdPackage: async (id, reason) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/package/remove`, { reason });
    return response.data;
  },
  /** An advance (deposit); may exceed the charges so far. Returns { paymentId, amount }. */
  takeIpdAdvance: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/advance`, payload);
    return response.data;
  },
  downloadAdvanceReceipt: async (paymentId) => {
    const response = await apiClient.get(`/hospital/ipd/advances/${paymentId}/receipt/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },
  /** Cancels an admission made by mistake; refundMode only when money was collected. */
  cancelIpdAdmission: async (id, reason, refundMode) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/cancel`, { reason, refundMode });
    return response.data;
  },
  cancelDischargePlan: async (id, reason) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/cancel-discharge-plan`, { reason });
    return response.data;
  },
  /** The IPD bill plus the bill of the OPD visit that led to the admission, with combined totals. */
  getIpdRelatedBills: async (ipdId) => {
    const response = await apiClient.get(`/hospital/billing/ipd/${ipdId}/related-bills`);
    return response.data;
  },
  getIpdBill: async (ipdId) => {
    const response = await apiClient.get(`/hospital/billing/ipd/${ipdId}/bill`);
    return response.data;
  },
  /** The discharge summary and the final IPD bill as one PDF (one print job at checkout). */
  downloadDischargePack: async (ipdId) => {
    const response = await apiClient.get(`/hospital/ipd/${ipdId}/discharge-pack/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },
  payBilling: async (billingId, payload) => {
    const response = await apiClient.post(`/hospital/billing/${billingId}/pay`, payload);
    return response.data;
  },
  /** Discount / concession (amount 0 removes it). Body: { amount, reason }. */
  discountBill: async (billingId, amount, reason) => {
    const response = await apiClient.post(`/hospital/billing/${billingId}/discount`, {
      amount,
      reason,
    });
    return response.data;
  },
  /** Admin only. Body: { amount, mode: CASH|CARD|UPI, reason }. */
  refundBill: async (billingId, amount, mode, reason, reduceBill = false) => {
    const response = await apiClient.post(`/hospital/billing/${billingId}/refund`, {
      amount,
      mode,
      reason,
      reduceBill,
    });
    return response.data;
  },
  /** Admin only. Anything collected is refunded via refundMode. */
  cancelBill: async (billingId, reason, refundMode) => {
    const response = await apiClient.post(`/hospital/billing/${billingId}/cancel`, {
      reason,
      refundMode,
    });
    return response.data;
  },
  /** Daily cash-closing report for a YYYY-MM-DD date. */
  getDailyCollection: async (date) => {
    const response = await apiClient.get('/hospital/billing/reports/daily-collection', {
      params: { date },
    });
    return response.data;
  },
  addIpdFollowup: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/followup`, payload);
    return response.data;
  },
  administerIpdItems: async (id, items) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/administer`, {
      administeredItems: items,
    });
    return response.data;
  },
  administerIpdHospitalItems: async (id, items) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/administer-hospital-items`, {
      items,
    });
    return response.data;
  },
  addIpdPrescription: async (id, payload) => {
    const response = await apiClient.post(`/hospital/ipd/${id}/prescriptions`, payload);
    return response.data;
  },
  stopPrescription: async (prescriptionId) => {
    const response = await apiClient.put(`/hospital/ipd/prescriptions/${prescriptionId}/stop`);
    return response.data;
  },
  changeBed: async (ipdId, newBedId, newWardId) => {
    const wardQuery = newWardId == null ? '' : `&newWardId=${encodeURIComponent(newWardId)}`;
    const response = await apiClient.put(
      `/hospital/ipd/${ipdId}/change-bed?newBedId=${newBedId}${wardQuery}`
    );
    return response.data;
  },

  /**
   * Get hospital-wide queue for today
   */
  getHospitalQueue: async () => {
    const response = await apiClient.get(`/hospital/opd/queue`);
    return response.data;
  },

  /**
   * Outstanding follow-ups.
   *
   * Reads /hospital/follow-ups, which only reads. The endpoint this replaced created an OPD and
   * a queue entry for every due follow-up as a side effect of the GET, so simply opening a
   * dashboard booked patients in who had not arrived.
   *
   * @param {{ timing?: 'DUE_TODAY'|'OVERDUE'|'UPCOMING', mine?: boolean, overdueDays?: number }} [options]
   */
  getFollowUps: async (options = {}) => {
    const params = new URLSearchParams();
    if (options.timing) params.set('timing', options.timing);
    if (options.mine) params.set('mine', 'true');
    if (options.overdueDays != null) params.set('overdueDays', String(options.overdueDays));
    const query = params.toString();
    const response = await apiClient.get(`/hospital/follow-ups${query ? `?${query}` : ''}`);
    return response.data;
  },

  /** Today's follow-ups only — the dashboard overview strip. */
  getTodaysFollowUps: async (options = {}) =>
    hospitalService.getFollowUps({ ...options, timing: 'DUE_TODAY' }),

  /**
   * The patient turned up: creates the follow-up OPD, queues them and bills as usual.
   * Deliberately not optimistic — callers re-fetch rather than guess the new state.
   */
  arriveFollowUp: async (medicalRecordId, problem) => {
    const response = await apiClient.post(`/hospital/follow-ups/${medicalRecordId}/arrive`, {
      problem: problem || null,
    });
    return response.data;
  },

  /** Moves the follow-up. It stays outstanding; only the date changes. */
  rescheduleFollowUp: async (medicalRecordId, { newFollowUpDate, instructions, reason }) => {
    const response = await apiClient.post(`/hospital/follow-ups/${medicalRecordId}/reschedule`, {
      newFollowUpDate,
      instructions: instructions || null,
      reason: reason || null,
    });
    return response.data;
  },

  /** Closes the follow-up without creating a visit. Doctor/admin only, server-enforced. */
  completeFollowUp: async (medicalRecordId, reason) => {
    const response = await apiClient.post(`/hospital/follow-ups/${medicalRecordId}/complete`, {
      reason: reason || null,
    });
    return response.data;
  },

  /** Calls the follow-up off. The reason is required by the server. */
  cancelFollowUp: async (medicalRecordId, reason) => {
    const response = await apiClient.post(`/hospital/follow-ups/${medicalRecordId}/cancel`, {
      reason,
    });
    return response.data;
  },

  /**
   * Get appointments for a specific doctor
   */
  /** `view='date'` with `date` (YYYY-MM-DD) returns only that day — what slot pickers need. */
  getAppointmentsByDoctor: async (doctorId, view, date) => {
    const params = new URLSearchParams();
    if (view) params.set('view', view);
    if (date) params.set('date', date);
    const query = params.toString() ? `?${params}` : '';
    const response = await apiClient.get(`/hospital/appointments/doctor/${doctorId}${query}`);
    return response.data;
  },

  /**
   * Get appointment by ID
   */
  getAppointmentById: async (id) => {
    const response = await apiClient.get(`/hospital/appointments/${id}`);
    return response.data;
  },

  /**
   * Delete appointment
   */
  deleteAppointment: async (id, reason) => {
    const query = reason ? `?reason=${encodeURIComponent(reason)}` : '';
    const response = await apiClient.delete(`/hospital/appointments/${id}${query}`);
    return response.data;
  },

  /**
   * Get appointments for a specific patient (History)
   */
  getAppointmentsByPatient: async (patientId) => {
    const response = await apiClient.get(`/hospital/appointments/patient/${patientId}`);
    return response.data;
  },

  /**
   * Get dashboard stats
   */
  getAppointmentStats: async () => {
    const response = await apiClient.get('/hospital/appointments/stats');
    return response.data;
  },

  /**
   * Get appointments for the logged-in doctor
   */
  getMyAppointments: async (view, search, page = 0, size = 10) => {
    let query = `?page=${page}&size=${size}`;
    if (view) query += `&view=${view}`;
    if (search) query += `&search=${encodeURIComponent(search)}`;
    const response = await apiClient.get(`/hospital/appointments/my-appointments${query}`);
    return response.data;
  },

  /**
   * Update appointment status (Legacy)
   * @param {number} id
   * @param {string} status
   * @param {string} reason
   */
  updateAppointmentStatus: async (id, status, reason) => {
    const response = await apiClient.put(`/hospital/appointments/${id}/status`, { status, reason });
    return response.data;
  },

  /**
   * Update appointment details (Status & Notes)
   * @param {number} id
   * @param {string} status
   * @param {string} notes
   */
  updateAppointment: async (id, status, notes) => {
    const response = await apiClient.put(`/hospital/appointments/${id}`, { status, notes });
    return response.data;
  },

  // ========== Billing APIs ==========

  /**
   * Get all billing records for the current hospital
   */
  getBillingRecords: async (page = 0, size = 10, status) => {
    let url = `/hospital/billing?page=${page}&size=${size}`;
    if (status) url += `&status=${encodeURIComponent(status)}`;
    const response = await apiClient.get(url);
    return response.data; // Returns Page object
  },

  /**
   * Create a new billing record
   */
  createBilling: async (billingData) => {
    const response = await apiClient.post('/hospital/billing', billingData);
    return response.data;
  },

  /**
   * Get billing record by ID
   */
  getBillingById: async (id) => {
    const response = await apiClient.get(`/hospital/billing/${id}`);
    return response.data;
  },

  // ========== Overview Dashboard APIs ==========

  /**
   * Get dashboard statistics for Hospital Admin Overview
   * Returns total patients, doctors, and today's appointments count
   */
  getGlobalStats: async () => {
    const response = await apiClient.get('/hospital/stats');
    return response.data;
  },

  getAnalyticsStats: async () => {
    const response = await apiClient.get('/hospital/stats/analytics');
    return response.data;
  },

  /**
   * Get today's appointments for Overview dashboard
   */
  getTodaysAppointments: async () => {
    const response = await apiClient.get('/hospital/appointments/today');
    return response.data;
  },

  /**
   * Get patient activity for a specific date (OPD, Appointment, IPD)
   * Used by Patient tab's Date toggle view
   */
  getPatientActivityByDate: async (date) => {
    const response = await apiClient.get(`/hospital/stats/patient-activity?date=${date}`);
    return response.data;
  },

  /**
   * Download patient activity PDF report for a specific date
   */
  downloadPatientActivityPdf: async (date) => {
    const response = await apiClient.get(`/hospital/stats/patient-activity/pdf?date=${date}`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  // ========== Audit Log APIs ==========

  getAuditLogs: async (searchTerm, role, limit) => {
    let url = '/hospital/audit-logs';
    const params = [];
    if (searchTerm) params.push(`search=${encodeURIComponent(searchTerm)}`);
    if (role) params.push(`role=${encodeURIComponent(role)}`);
    if (limit) params.push(`limit=${limit}`);
    if (params.length > 0) {
      url += `?${params.join('&')}`;
    }
    const response = await apiClient.get(url);
    return response.data;
  },

  /**
   * One page of the audit trail, any period: { content, page, size, totalPages, totalElements }.
   * `range` is { from, to } (YYYY-MM-DD, both optional, the "to" day included).
   */
  getAuditLogsPage: async (searchTerm, role, page, size, range = {}) => {
    const params = { page, size };
    if (searchTerm) params.search = searchTerm;
    if (role && role !== 'ALL') params.role = role;
    if (range.from) params.from = range.from;
    if (range.to) params.to = range.to;
    const response = await apiClient.get('/hospital/audit-logs', { params });
    return response.data;
  },

  /** Paged pharmacy audit trail, same shape and filters as getAuditLogsPage. */
  getPharmacyAuditLogsPage: async (searchTerm, role, page, size, range = {}) => {
    const params = { page, size };
    if (searchTerm) params.search = searchTerm;
    if (role && role !== 'ALL') params.role = role;
    if (range.from) params.from = range.from;
    if (range.to) params.to = range.to;
    const response = await apiClient.get('/hospital/audit-logs/pharmacy', { params });
    return response.data;
  },

  // Pharmacy-specific audit logs (SUPPLIER, MEDICINE_BATCH, PURCHASE_INVOICE, PHARMACY_SALE)
  getPharmacyAuditLogs: async (searchTerm, role) => {
    let url = '/hospital/audit-logs/pharmacy';
    const params = [];
    if (searchTerm) params.push(`search=${encodeURIComponent(searchTerm)}`);
    if (role) params.push(`role=${encodeURIComponent(role)}`);
    if (params.length > 0) {
      url += `?${params.join('&')}`;
    }
    const response = await apiClient.get(url);
    return response.data;
  },

  // ========== Hospital Settings / Fees ==========
  getHospitalFees: async () => {
    const response = await apiClient.get('/hospital/settings/fees');
    return response.data;
  },

  updateHospitalFees: async (fees) => {
    const response = await apiClient.put('/hospital/settings/fees', fees);
    return response.data;
  },

  getCustomFees: async () => {
    const response = await apiClient.get('/hospital/settings/fees/custom');
    return response.data;
  },

  addCustomFee: async (feeData) => {
    const response = await apiClient.post('/hospital/settings/fees/custom', feeData);
    return response.data;
  },

  updateCustomFee: async (id, feeData) => {
    const response = await apiClient.put(`/hospital/settings/fees/custom/${id}`, feeData);
    return response.data;
  },

  deleteCustomFee: async (id) => {
    const response = await apiClient.delete(`/hospital/settings/fees/custom/${id}`);
    return response.data;
  },

  getConsultationNotePresets: async (fieldType) => {
    const response = await apiClient.get(
      `/hospital/consultation-note-presets?fieldType=${fieldType}`
    );
    return response.data;
  },

  createConsultationNotePreset: async (data) => {
    const response = await apiClient.post('/hospital/consultation-note-presets', data);
    return response.data;
  },

  updateConsultationNotePreset: async (id, data) => {
    const response = await apiClient.put(`/hospital/consultation-note-presets/${id}`, data);
    return response.data;
  },

  deleteConsultationNotePreset: async (id) => {
    const response = await apiClient.delete(`/hospital/consultation-note-presets/${id}`);
    return response.data;
  },

  getPrescriptionPresets: async () => {
    const response = await apiClient.get('/hospital/prescription-presets');
    return response.data;
  },

  createPrescriptionPreset: async (data) => {
    const response = await apiClient.post('/hospital/prescription-presets', data);
    return response.data;
  },

  // ─── In-Clinic presets (bundles of stock medicines administered in the clinic) ──────
  // Same endpoints as prescription presets, split by presetType on the server.
  getInClinicPresets: async () => {
    const response = await apiClient.get('/hospital/prescription-presets', {
      params: { type: 'IN_CLINIC' },
    });
    return response.data;
  },

  createInClinicPreset: async (data) => {
    const response = await apiClient.post('/hospital/prescription-presets', {
      ...data,
      presetType: 'IN_CLINIC',
    });
    return response.data;
  },

  updateInClinicPreset: async (id, data) => {
    const response = await apiClient.put(`/hospital/prescription-presets/${id}`, {
      ...data,
      presetType: 'IN_CLINIC',
    });
    return response.data;
  },

  deleteInClinicPreset: async (id) => {
    const response = await apiClient.delete(`/hospital/prescription-presets/${id}`);
    return response.data;
  },

  updatePrescriptionPreset: async (id, data) => {
    const response = await apiClient.put(`/hospital/prescription-presets/${id}`, data);
    return response.data;
  },

  deletePrescriptionPreset: async (id) => {
    const response = await apiClient.delete(`/hospital/prescription-presets/${id}`);
    return response.data;
  },

  updateBillItems: async (billId, items) => {
    const response = await apiClient.put(`/hospital/billing/${billId}/items`, items);
    return response.data;
  },

  getHospitalOperationsSettings: async () => {
    const response = await apiClient.get('/hospital/settings/operations');
    return response.data;
  },

  updateHospitalOperationsSettings: async (settings) => {
    const response = await apiClient.put('/hospital/settings/operations', settings);
    return response.data;
  },

  updateBarcodeSetting: async (barcodeEnabled) => {
    const response = await apiClient.put('/hospital/settings/barcode', { barcodeEnabled });
    return response.data;
  },

  // Print Settings (pages in the consultation print) + bill payment timing. Partial update.
  updatePrintPaymentSettings: async (settings) => {
    const response = await apiClient.put('/hospital/settings/print-payment', settings);
    return response.data;
  },

  updateSeparateNurseLoginSetting: async (separateNurseLogin) => {
    const response = await apiClient.put('/hospital/settings/nurse-login', { separateNurseLogin });
    return response.data;
  },

  updateOtInchargeSetting: async (otInchargeEnabled) => {
    const response = await apiClient.put('/hospital/settings/ot-incharge', { otInchargeEnabled });
    return response.data;
  },

  /**
   * Get history for specific entity
   */
  getEntityHistory: async (entityType, entityId) => {
    const response = await apiClient.get(`/hospital/audit-logs/${entityType}/${entityId}`);
    return response.data;
  },

  // ========== Support & FAQ APIs ==========
  // Tenant-scoped: the interceptor rewrites /hospital/ -> /clinic/ or /pharmacy/ for the
  // logged-in tenant, and the backend returns only that tenant type's FAQs. This replaces
  // the old /api/public/faqs call, which leaked every tenant's FAQs to every admin.
  getPublicFaqs: async () => {
    const response = await apiClient.get('/hospital/faqs');
    return response.data;
  },

  getTickets: async () => {
    const response = await apiClient.get('/hospital/tickets');
    return response.data;
  },

  createTicket: async (ticketData) => {
    const response = await apiClient.post('/hospital/tickets', ticketData);
    return response.data;
  },

  // ========== Hospital Inventory & Patient Bills ==========
  getPatientBills: async (patientId) => {
    const response = await apiClient.get(`/hospital/billing/patient/${patientId}`);
    return response.data;
  },

  getGlobalMasterItems: async () => {
    const response = await apiClient.get('/hospital/inventory-master');
    return response.data;
  },

  getHospitalServices: async () => {
    const response = await apiClient.get('/hospital/services');
    return response.data;
  },

  createHospitalService: async (data) => {
    const response = await apiClient.post('/hospital/services', data);
    return response.data;
  },

  updateHospitalService: async (id, data) => {
    const response = await apiClient.put(`/hospital/services/${id}`, data);
    return response.data;
  },

  deleteHospitalService: async (id) => {
    const response = await apiClient.delete(`/hospital/services/${id}`);
    return response.data;
  },

  getLowStockItems: async () => {
    const response = await apiClient.get('/hospital/hospital-inventory/low-stock');
    return response.data;
  },

  getHospitalInventory: async () => {
    const response = await apiClient.get('/hospital/hospital-inventory/inventory');
    return response.data;
  },

  addHospitalInventory: async (stock) => {
    const response = await apiClient.post('/hospital/hospital-inventory/inventory', stock);
    return response.data;
  },

  updateHospitalInventory: async (id, stock) => {
    const response = await apiClient.put(`/hospital/hospital-inventory/inventory/${id}`, stock);
    return response.data;
  },

  deleteHospitalInventory: async (id) => {
    const response = await apiClient.delete(`/hospital/hospital-inventory/inventory/${id}`);
    return response.data;
  },

  getHospitalInventoryPurchases: async () => {
    const response = await apiClient.get('/hospital/hospital-inventory/purchases');
    return response.data;
  },

  addHospitalInventoryPurchase: async (purchase) => {
    const response = await apiClient.post('/hospital/hospital-inventory/purchases', purchase);
    return response.data;
  },

  getMedicinePurchases: async () => {
    const response = await apiClient.get('/hospital/medicines/purchases');
    return response.data;
  },

  addMedicinePurchase: async (purchase) => {
    const response = await apiClient.post('/hospital/medicines/purchases', purchase);
    return response.data;
  },

  downloadOpdMedicinesList: async (opdId) => {
    const response = await apiClient.get(`/hospital/patients/opd/${opdId}/medicines/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  downloadIpdPrescription: async (ipdId) => {
    const response = await apiClient.get(`/hospital/patients/ipd/${ipdId}/prescription/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  /** The printable discharge summary (once the doctor has planned the discharge). */
  downloadDischargeSummary: async (ipdId) => {
    const response = await apiClient.get(`/hospital/ipd/${ipdId}/discharge-summary/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  downloadIpdMedicinesList: async (ipdId) => {
    const response = await apiClient.get(`/hospital/patients/ipd/${ipdId}/medicines/pdf`, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  downloadPatientsReportPdf: async (date = '') => {
    let url = `/hospital/patients/report/pdf`;
    if (date) url += `?date=${encodeURIComponent(date)}`;
    const response = await apiClient.get(url, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  downloadOpdReportPdf: async (date = '', status = '', reportType = '') => {
    let url = `/hospital/opd/report/pdf?`;
    const params = [];
    if (date) params.push(`date=${encodeURIComponent(date)}`);
    if (status) params.push(`status=${encodeURIComponent(status)}`);
    if (reportType) params.push(`reportType=${encodeURIComponent(reportType)}`);
    url += params.join('&');
    const response = await apiClient.get(url, {
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },

  getConsultationStatements: async (category = '', query = '') => {
    const params = {};
    if (category) params.category = category;
    if (query) params.query = query;
    const response = await apiClient.get('/hospital/consultation-statements', { params });
    return response.data;
  },

  // ICU Cleaning Task APIs
  getIcuCleaningTasks: async (status = '') => {
    let url = '/hospital/icu/cleaning';
    if (status) url += `?status=${encodeURIComponent(status)}`;
    const response = await apiClient.get(url);
    return response.data;
  },

  createIcuCleaningTask: async (taskData) => {
    const response = await apiClient.post('/hospital/icu/cleaning', taskData);
    return response.data;
  },

  updateIcuCleaningTaskStatus: async (taskId, status) => {
    const response = await apiClient.put(`/hospital/icu/cleaning/${taskId}/status`, { status });
    return response.data;
  },

  deleteIcuCleaningTask: async (taskId) => {
    const response = await apiClient.delete(`/hospital/icu/cleaning/${taskId}`);
    return response.data;
  },
};

export default hospitalService;
