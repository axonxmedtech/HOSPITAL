import apiClient from './apiService';

/** privacyService - patient privacy notice, grievance officer and patient consent (DPDP Phase 2). */
const privacyService = {
  notice: async () => (await apiClient.get('/hospital/privacy/notice')).data,
  versions: async () => (await apiClient.get('/hospital/privacy/notices')).data,
  openDraft: async (fromTemplate = false) =>
    (await apiClient.post('/hospital/privacy/notices/draft', null, { params: { fromTemplate } }))
      .data,
  updateDraft: async (id, payload) =>
    (await apiClient.put(`/hospital/privacy/notices/${id}`, payload)).data,
  publish: async (id) => (await apiClient.post(`/hospital/privacy/notices/${id}/publish`)).data,
  settings: async () => (await apiClient.get('/hospital/privacy/settings')).data,
  updateSettings: async (payload) =>
    (await apiClient.put('/hospital/privacy/settings', payload)).data,

  consent: async (patientId) =>
    (await apiClient.get(`/hospital/patients/${encodeURIComponent(patientId)}/privacy-consent`))
      .data,
  recordConsent: async (patientId, choice) =>
    (
      await apiClient.post(
        `/hospital/patients/${encodeURIComponent(patientId)}/privacy-consent`,
        choice
      )
    ).data,
  withdrawConsent: async (patientId, reason) =>
    (
      await apiClient.post(
        `/hospital/patients/${encodeURIComponent(patientId)}/privacy-consent/withdraw`,
        { reason }
      )
    ).data,
  // Patients' rights requests and grievances (DPDP Phase 3)
  createRequest: async (payload) =>
    (await apiClient.post('/hospital/privacy/requests', payload)).data,
  listRequests: async ({ view = 'OPEN', type = '', page = 0, size = 50 } = {}) =>
    (
      await apiClient.get('/hospital/privacy/requests', {
        params: { view, type: type || undefined, page, size },
      })
    ).data,
  requestDetail: async (id) => (await apiClient.get(`/hospital/privacy/requests/${id}`)).data,
  changeRequestStatus: async (id, status, note) =>
    (await apiClient.post(`/hospital/privacy/requests/${id}/status`, { status, note })).data,
  patientRequests: async (patientId) =>
    (await apiClient.get(`/hospital/patients/${encodeURIComponent(patientId)}/privacy-requests`))
      .data,
  slipPath: (patientId, lang) =>
    `/hospital/patients/${encodeURIComponent(patientId)}/privacy-consent/pdf?lang=${lang}`,
};

export const REQUEST_TYPES = [
  {
    value: 'ACCESS',
    label: 'Access – a summary of their data',
    hint: 'Print the Patient File for them.',
  },
  {
    value: 'CORRECTION',
    label: 'Correction / update',
    hint: 'Edit the patient; the change is audited.',
  },
  {
    value: 'ERASURE',
    label: 'Erasure',
    hint: 'Medical and billing records must be kept by law. Record what was removed, or refuse with the legal reason.',
  },
  { value: 'NOMINATION', label: 'Nominate someone to act for them', hint: '' },
  { value: 'GRIEVANCE', label: 'Grievance / complaint', hint: '' },
];
export const requestTypeLabel = (t) =>
  (REQUEST_TYPES.find((x) => x.value === t)?.label || t || '').split(' – ')[0];
export const REQUEST_STATUS_LABEL = {
  OPEN: 'Open',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
  REJECTED: 'Refused',
};

export const NOTICE_LANGUAGES = [
  { value: 'EN', label: 'English' },
  { value: 'HI', label: 'हिंदी (Hindi)' },
  { value: 'MR', label: 'मराठी (Marathi)' },
];

/** The notice text in a language, falling back to English. */
export const noticeText = (notice, lang) => {
  if (!notice) return '';
  const byLang = { HI: notice.contentHi, MR: notice.contentMr };
  const t = byLang[lang] ?? notice.contentEn;
  return t?.trim() ? t : notice.contentEn;
};

/** Whole years from a "YYYY-MM-DD" date of birth. */
export const isMinor = (dateOfBirth) => {
  if (!dateOfBirth) return false;
  const dob = new Date(`${dateOfBirth}T00:00:00`);
  if (Number.isNaN(dob.getTime())) return false;
  const now = new Date();
  let age = now.getFullYear() - dob.getFullYear();
  if (
    now.getMonth() < dob.getMonth() ||
    (now.getMonth() === dob.getMonth() && now.getDate() < dob.getDate())
  )
    age -= 1;
  return age < 18;
};

/** Client-side check matching PatientConsentService; '' when the choice is complete. */
export const consentChoiceError = (
  choice,
  dateOfBirth,
  { allowPending = true, minor = undefined } = {}
) => {
  const c = choice || {};
  if (c.status === 'PENDING' && allowPending) return '';
  if (c.status !== 'GIVEN')
    return allowPending
      ? 'Record privacy consent, or choose "Emergency – take consent later"'
      : 'Choose who gave consent';
  const under18 = minor === undefined ? isMinor(dateOfBirth) : minor;
  if (under18 && c.givenBy !== 'GUARDIAN')
    return 'Patient is under 18: consent must be given by a parent or guardian';
  if (c.givenBy !== 'PATIENT' && c.givenBy !== 'GUARDIAN') return 'Choose who gave consent';
  if (c.givenBy === 'GUARDIAN') {
    if (!c.guardianName || c.guardianName.trim().length < 2) return "Enter the guardian's name";
    if (!c.guardianRelation || c.guardianRelation.trim().length < 2)
      return "Enter the guardian's relationship";
  }
  return '';
};

export default privacyService;
