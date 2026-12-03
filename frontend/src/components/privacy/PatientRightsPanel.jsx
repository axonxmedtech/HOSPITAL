import React, { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../context/ToastContext';
import privacyService, {
  REQUEST_STATUS_LABEL,
  REQUEST_TYPES,
  requestTypeLabel,
} from '../../services/privacyService';
import { extractApiError } from '../../utils/apiError';

const formatDay = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleDateString('en-IN');
};

const empty = {
  type: 'ACCESS',
  self: true,
  requesterName: '',
  requesterRelation: '',
  requesterContact: '',
  details: '',
  nomineeName: '',
  nomineeRelation: '',
  nomineeContact: '',
};

/**
 * A patient's DPDP rights requests (access, correction, erasure, nomination, grievance): log a new
 * one at the desk, see their status and due dates, and the patient's current nominee. The admin
 * works and closes requests in Settings → Privacy Requests.
 */
const PatientRightsPanel = ({ patientId, patientName }) => {
  const { success, error: toastError } = useToast();
  const [data, setData] = useState(null);
  const [form, setForm] = useState(null);
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    try {
      const res = await privacyService.patientRequests(patientId);
      setData(res?.data || null);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load privacy requests'));
    }
  }, [patientId, toastError]);

  useEffect(() => {
    if (patientId) load();
  }, [patientId, load]);

  const submit = async () => {
    const f = form;
    const requesterName = f.self ? patientName || '' : f.requesterName;
    if (!requesterName || requesterName.trim().length < 2) {
      setFormError("Enter the requester's name");
      return;
    }
    if (f.details.trim().length < 3) {
      setFormError('Write what is being asked');
      return;
    }
    if (
      f.type === 'NOMINATION' &&
      (f.nomineeName.trim().length < 2 || f.nomineeRelation.trim().length < 2)
    ) {
      setFormError("Enter the nominee's name and relationship");
      return;
    }
    setSaving(true);
    try {
      await privacyService.createRequest({
        patientId,
        type: f.type,
        requesterName: requesterName.trim(),
        requesterRelation: f.self ? 'SELF' : f.requesterRelation,
        requesterContact: f.requesterContact,
        details: f.details,
        nomineeName: f.nomineeName,
        nomineeRelation: f.nomineeRelation,
        nomineeContact: f.nomineeContact,
      });
      success('Request logged. It is due within 90 days.');
      setForm(null);
      setFormError('');
      load();
    } catch (err) {
      setFormError(extractApiError(err, 'Could not log the request'));
    } finally {
      setSaving(false);
    }
  };

  const input = 'mt-1 w-full border border-gray-300 rounded-lg px-3 py-2';
  const hint = form && REQUEST_TYPES.find((t) => t.value === form.type)?.hint;

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="text-sm text-gray-700">
          Nominee:{' '}
          {data?.nominee ? (
            <span className="font-semibold">
              {data.nominee.name} ({data.nominee.relation})
              {data.nominee.contact ? `, ${data.nominee.contact}` : ''}
            </span>
          ) : (
            <span className="text-gray-500">none</span>
          )}
        </div>
        {!form && (
          <button
            type="button"
            onClick={() => setForm({ ...empty })}
            className="px-3 py-1.5 rounded-lg border border-gray-300 text-sm font-semibold print:hidden"
          >
            Log a request
          </button>
        )}
      </div>

      {form && (
        <div className="border border-gray-200 rounded-xl p-4 space-y-3 text-sm">
          <label className="block text-gray-700">
            <span>Kind of request</span>
            <select
              className={input}
              value={form.type}
              onChange={(e) => setForm({ ...form, type: e.target.value })}
            >
              {REQUEST_TYPES.map((t) => (
                <option key={t.value} value={t.value}>
                  {t.label}
                </option>
              ))}
            </select>
          </label>
          {hint && <p className="text-xs text-gray-600">{hint}</p>}
          <label className="flex items-center gap-2 text-gray-700">
            <input
              type="checkbox"
              checked={form.self}
              onChange={(e) => setForm({ ...form, self: e.target.checked })}
            />
            <span>Asked by the patient themself</span>
          </label>
          {!form.self && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="text-gray-700">
                <span>Requester&apos;s name</span>
                <input
                  className={input}
                  value={form.requesterName}
                  maxLength={120}
                  onChange={(e) => setForm({ ...form, requesterName: e.target.value })}
                />
              </label>
              <label className="text-gray-700">
                <span>Relationship to patient</span>
                <input
                  className={input}
                  value={form.requesterRelation}
                  maxLength={60}
                  onChange={(e) => setForm({ ...form, requesterRelation: e.target.value })}
                />
              </label>
            </div>
          )}
          <label className="block text-gray-700">
            <span>Contact for the reply (phone or email)</span>
            <input
              className={input}
              value={form.requesterContact}
              maxLength={120}
              onChange={(e) => setForm({ ...form, requesterContact: e.target.value })}
            />
          </label>
          {form.type === 'NOMINATION' && (
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <label className="text-gray-700">
                <span>Nominee&apos;s name</span>
                <input
                  className={input}
                  value={form.nomineeName}
                  maxLength={120}
                  onChange={(e) => setForm({ ...form, nomineeName: e.target.value })}
                />
              </label>
              <label className="text-gray-700">
                <span>Nominee&apos;s relationship</span>
                <input
                  className={input}
                  value={form.nomineeRelation}
                  maxLength={60}
                  onChange={(e) => setForm({ ...form, nomineeRelation: e.target.value })}
                />
              </label>
              <label className="text-gray-700">
                <span>Nominee&apos;s contact</span>
                <input
                  className={input}
                  value={form.nomineeContact}
                  maxLength={120}
                  onChange={(e) => setForm({ ...form, nomineeContact: e.target.value })}
                />
              </label>
            </div>
          )}
          <label className="block text-gray-700">
            <span>What is being asked</span>
            <textarea
              className={input}
              rows={3}
              value={form.details}
              maxLength={2000}
              onChange={(e) => setForm({ ...form, details: e.target.value })}
            />
          </label>
          {formError && <p className="text-red-600">{formError}</p>}
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setForm(null)}
              className="px-3 py-1.5 rounded-lg border"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={submit}
              className="px-3 py-1.5 rounded-lg bg-blue-600 text-white font-semibold disabled:opacity-50"
            >
              Log request
            </button>
          </div>
        </div>
      )}

      {data?.requests?.length > 0 ? (
        <table className="w-full text-sm">
          <thead>
            <tr className="text-left text-gray-500 border-b">
              <th className="py-1 pr-2">Received</th>
              <th className="py-1 pr-2">Request</th>
              <th className="py-1 pr-2">Status</th>
              <th className="py-1 pr-2">Due / outcome</th>
            </tr>
          </thead>
          <tbody>
            {data.requests.map((r) => (
              <tr key={r.id} className="border-b last:border-0 align-top">
                <td className="py-1 pr-2 whitespace-nowrap">{formatDay(r.receivedAt)}</td>
                <td className="py-1 pr-2">
                  <div className="font-medium">{requestTypeLabel(r.type)}</div>
                  <div className="text-gray-600">{r.details}</div>
                </td>
                <td className="py-1 pr-2">{REQUEST_STATUS_LABEL[r.status] || r.status}</td>
                <td className="py-1 pr-2">
                  {r.resolution ? (
                    r.resolution
                  ) : (
                    <span className={r.overdue ? 'text-red-700 font-semibold' : ''}>
                      {r.overdue ? 'Overdue — ' : 'Due '}
                      {formatDay(r.dueAt)}
                    </span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        data && <p className="text-sm text-gray-500">No requests from this patient.</p>
      )}
    </div>
  );
};

export default PatientRightsPanel;
