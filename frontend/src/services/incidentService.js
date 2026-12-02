import apiClient from './apiService';

/**
 * incidentService - the breach register (DPDP Phase 4). `scope` 'platform' = AxonX's own incidents
 * (Super Admin, /platform/incidents); 'facility' = the facility's own (admin, /hospital/incidents,
 * rewritten to /clinic or /pharmacy for those tenants).
 */
const base = (scope) => (scope === 'platform' ? '/platform/incidents' : '/hospital/incidents');

const incidentService = {
  list: async (scope, view = 'OPEN', page = 0) =>
    (await apiClient.get(base(scope), { params: { view, page, size: 50 } })).data,
  create: async (scope, payload) => (await apiClient.post(base(scope), payload)).data,
  detail: async (scope, id) => (await apiClient.get(`${base(scope)}/${id}`)).data,
  update: async (scope, id, payload) => (await apiClient.put(`${base(scope)}/${id}`, payload)).data,
  report: async (scope, id, payload) =>
    (await apiClient.post(`${base(scope)}/${id}/reports`, payload)).data,
  note: async (scope, id, note) =>
    (await apiClient.post(`${base(scope)}/${id}/notes`, { note })).data,
  notifyFacilities: async (id, hospitalPublicIds, message) =>
    (await apiClient.post(`/platform/incidents/${id}/notify`, { hospitalPublicIds, message })).data,
  notices: async () => (await apiClient.get('/hospital/incidents/notices')).data,
  acknowledge: async (noticeId) =>
    (await apiClient.post(`/hospital/incidents/notices/${noticeId}/acknowledge`)).data,

  /** Super Admin: download a facility's full data export (ZIP). Returns false if cancelled. */
  exportFacility: async (hospital) => {
    const reason = globalThis.prompt(
      `Export ALL data of ${hospital.name}?\n\nThis is a full copy of their patients and records. Give the reason (it is audited):`
    );
    if (!reason || reason.trim().length < 5) return false;
    const res = await apiClient.get(
      `/platform/hospitals/${encodeURIComponent(hospital.publicId)}/export`,
      { params: { reason: reason.trim() }, responseType: 'blob', timeout: 600000 }
    );
    const url = URL.createObjectURL(res.data);
    const a = document.createElement('a');
    a.href = url;
    a.download = `export-${hospital.publicId}.zip`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
    return true;
  },
};

export const SEVERITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
export const INCIDENT_STATUSES = ['OPEN', 'CONTAINED', 'RESOLVED', 'CLOSED'];
export const DEADLINE_TONE = {
  PENDING: 'bg-amber-50 text-amber-800',
  OVERDUE: 'bg-red-100 text-red-800',
  ON_TIME: 'bg-emerald-50 text-emerald-800',
  LATE: 'bg-orange-100 text-orange-800',
};
export const DEADLINE_LABEL = {
  PENDING: 'due',
  OVERDUE: 'OVERDUE',
  ON_TIME: 'done on time',
  LATE: 'done late',
};

export default incidentService;
