import apiClient from './apiService';

/**
 * legalService - platform legal documents (Terms, DPA, Privacy Policy ...) and acceptance.
 * /hospital/... paths are rewritten to /clinic or /pharmacy for those tenants by apiService.
 */
const legalService = {
  // Staff side
  pending: async () => (await apiClient.get('/hospital/legal/pending')).data,
  accept: async (payload) => (await apiClient.post('/hospital/legal/accept', payload)).data,
  facilityRecord: async (page = 0, size = 50) =>
    (await apiClient.get('/hospital/legal/acceptances', { params: { page, size } })).data,

  // Public (no login)
  publicIndex: async () => (await apiClient.get('/api/public/legal')).data,
  publicDocument: async (type) =>
    (await apiClient.get(`/api/public/legal/${encodeURIComponent(type)}`)).data,

  // Super Admin
  listDocuments: async () => (await apiClient.get('/platform/legal/documents')).data,
  createDraft: async (payload) => (await apiClient.post('/platform/legal/documents', payload)).data,
  updateDraft: async (id, payload) =>
    (await apiClient.put(`/platform/legal/documents/${id}`, payload)).data,
  publish: async (id) => (await apiClient.post(`/platform/legal/documents/${id}/publish`)).data,
  discard: async (id) => (await apiClient.post(`/platform/legal/documents/${id}/discard`)).data,
  facilityStatus: async (page = 0, size = 50) =>
    (await apiClient.get('/platform/legal/status', { params: { page, size } })).data,
};

/** Fired by apiService when the server refuses a change with LEGAL_ACCEPTANCE_REQUIRED. */
export const LEGAL_REQUIRED_EVENT = 'hms:legal-acceptance-required';

/** URL slug for a document type: TERMS_OF_SERVICE -> terms-of-service. */
export const legalSlug = (docType) =>
  String(docType || '')
    .toLowerCase()
    .replaceAll('_', '-');

export default legalService;
