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
  slipPath: (patientId, lang) =>
    `/hospital/patients/${encodeURIComponent(patientId)}/privacy-consent/pdf?lang=${lang}`,
};

export const NOTICE_LANGUAGES = [
  { value: 'EN', label: 'English' },
  { value: 'HI', label: 'हिंदी (Hindi)' },
  { value: 'MR', label: 'मराठी (Marathi)' },
];

/** The notice text in a language, falling back to English. */
export const noticeText = (notice, lang) => {
  if (!notice) return '';
  const t = lang === 'HI' ? notice.contentHi : lang === 'MR' ? notice.contentMr : notice.contentEn;
  return t && t.trim() ? t : notice.contentEn;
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
