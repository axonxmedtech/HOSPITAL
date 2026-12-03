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
const formatWhen = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleString('en-IN');
};

const VIEWS = [
  { id: 'OPEN', label: 'Open' },
  { id: 'OVERDUE', label: 'Overdue' },
  { id: 'CLOSED', label: 'Closed' },
  { id: 'ALL', label: 'All' },
];

/**
 * Admin Settings → Privacy Requests (DPDP Phase 3): every patient's access / correction / erasure /
 * nomination request and grievance, oldest due first, with the history and the actions to work
 * and close each one (a written outcome is required to close).
 */
const PrivacyRequestsCard = () => {
  const { success, error: toastError } = useToast();
  const [view, setView] = useState('OPEN');
  const [type, setType] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [selected, setSelected] = useState(null);
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    try {
      const res = await privacyService.listRequests({ view, type, page });
      setData(res?.data || null);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load privacy requests'));
    }
  }, [view, type, page, toastError]);

  useEffect(() => {
    load();
  }, [load]);

  const open = async (id) => {
    try {
      const res = await privacyService.requestDetail(id);
      setSelected(res?.data || null);
      setNote('');
    } catch (err) {
      toastError(extractApiError(err, 'Could not open the request'));
    }
  };

  const act = async (status) => {
    setSaving(true);
    try {
      const res = await privacyService.changeRequestStatus(selected.id, status, note);
      setSelected(res?.data || null);
      setNote('');
      success('Updated');
      load();
    } catch (err) {
      toastError(extractApiError(err, 'Could not update the request'));
    } finally {
      setSaving(false);
    }
  };

  const closed = selected && (selected.status === 'COMPLETED' || selected.status === 'REJECTED');
  const hint = selected && REQUEST_TYPES.find((t) => t.value === selected.type)?.hint;

  return (
    <div className="bg-white rounded-2xl border border-gray-200 p-6 space-y-4">
      <div>
        <h2 className="text-lg font-bold text-gray-900">Privacy requests &amp; grievances</h2>
        <p className="text-sm text-gray-600">
          Patients&apos; requests under the DPDP Act, logged by the front desk. Answer each within
          90 days and write down the outcome.
          {data ? ` ${data.openCount} open, ${data.overdueCount} overdue.` : ''}
        </p>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {VIEWS.map((v) => (
          <button
            key={v.id}
            type="button"
            onClick={() => {
              setView(v.id);
              setPage(0);
            }}
            className={`px-3 py-1.5 rounded-lg text-sm font-semibold ${
              view === v.id
                ? 'bg-blue-600 text-white'
                : 'bg-white border border-gray-300 text-gray-700'
            }`}
          >
            {v.label}
          </button>
        ))}
        <select
          aria-label="Request type"
          className="ml-auto border border-gray-300 rounded-lg px-2 py-1 text-sm"
          value={type}
          onChange={(e) => {
            setType(e.target.value);
            setPage(0);
          }}
        >
          <option value="">All kinds</option>
          {REQUEST_TYPES.map((t) => (
            <option key={t.value} value={t.value}>
              {requestTypeLabel(t.value)}
            </option>
          ))}
        </select>
      </div>

      {data?.content?.length === 0 && <p className="text-sm text-gray-500">Nothing here.</p>}
      {data?.content?.length > 0 && (
        <div className="overflow-x-auto">
          <table className="min-w-full text-sm">
            <thead>
              <tr className="text-left text-gray-500 border-b">
                <th className="py-2 pr-3">Due</th>
                <th className="py-2 pr-3">Kind</th>
                <th className="py-2 pr-3">Patient / requester</th>
                <th className="py-2 pr-3">Status</th>
                <th className="py-2 pr-3" />
              </tr>
            </thead>
            <tbody>
              {data.content.map((r) => (
                <tr key={r.id} className="border-b last:border-0">
                  <td
                    className={`py-2 pr-3 whitespace-nowrap ${r.overdue ? 'text-red-700 font-semibold' : ''}`}
                  >
                    {formatDay(r.dueAt)}
                    {r.overdue ? ' (overdue)' : ''}
                  </td>
                  <td className="py-2 pr-3">{requestTypeLabel(r.type)}</td>
                  <td className="py-2 pr-3">
                    {r.patientName ? (
                      <a
                        href={`/patients/${encodeURIComponent(r.patientPublicId)}/file`}
                        className="text-blue-700 hover:underline"
                      >
                        {r.patientName}
                      </a>
                    ) : (
                      <span className="text-gray-500">Not a registered patient</span>
                    )}
                    <div className="text-xs text-gray-500">
                      {r.requesterName}
                      {r.requesterRelation && r.requesterRelation !== 'SELF'
                        ? ` (${r.requesterRelation})`
                        : ''}
                    </div>
                  </td>
                  <td className="py-2 pr-3">{REQUEST_STATUS_LABEL[r.status] || r.status}</td>
                  <td className="py-2 pr-3 text-right">
                    <button
                      type="button"
                      className="text-blue-700 hover:underline"
                      onClick={() => open(r.id)}
                    >
                      View
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {data?.totalPages > 1 && (
        <div className="flex justify-end gap-2">
          <button
            type="button"
            disabled={page === 0}
            onClick={() => setPage((p) => p - 1)}
            className="px-3 py-1 border rounded disabled:opacity-40"
          >
            Previous
          </button>
          <button
            type="button"
            disabled={page + 1 >= data.totalPages}
            onClick={() => setPage((p) => p + 1)}
            className="px-3 py-1 border rounded disabled:opacity-40"
          >
            Next
          </button>
        </div>
      )}

      {selected && (
        <div
          className="border border-gray-200 rounded-xl p-4 space-y-3 text-sm"
          aria-label="Request detail"
        >
          <div className="flex flex-wrap justify-between gap-2">
            <h3 className="font-bold text-gray-900">
              {requestTypeLabel(selected.type)} — {REQUEST_STATUS_LABEL[selected.status]}
            </h3>
            <button
              type="button"
              className="text-gray-500 hover:underline"
              onClick={() => setSelected(null)}
            >
              Close
            </button>
          </div>
          <p>
            <span className="text-gray-500">From:</span> {selected.requesterName}
            {selected.requesterRelation ? ` (${selected.requesterRelation})` : ''}
            {selected.requesterContact ? ` · ${selected.requesterContact}` : ''}
          </p>
          <p>
            <span className="text-gray-500">Asked:</span> {selected.details}
          </p>
          {selected.type === 'NOMINATION' && (
            <p>
              <span className="text-gray-500">Nominee:</span> {selected.nomineeName} (
              {selected.nomineeRelation})
              {selected.nomineeContact ? `, ${selected.nomineeContact}` : ''}
            </p>
          )}
          <p>
            <span className="text-gray-500">Received</span> {formatDay(selected.receivedAt)} ·{' '}
            <span className={selected.overdue ? 'text-red-700 font-semibold' : 'text-gray-500'}>
              due {formatDay(selected.dueAt)}
            </span>
          </p>
          {hint && <p className="text-xs text-gray-600 bg-gray-50 rounded px-2 py-1">{hint}</p>}
          {selected.resolution && (
            <p>
              <span className="text-gray-500">Outcome:</span> {selected.resolution}
            </p>
          )}
          <ol className="text-xs text-gray-600 space-y-1 border-l-2 border-gray-200 pl-3">
            {(selected.events || []).map((e, i) => (
              <li key={i}>
                {formatWhen(e.performedAt)} · {e.performedBy} ·{' '}
                {e.fromStatus && e.fromStatus !== e.toStatus
                  ? `${REQUEST_STATUS_LABEL[e.fromStatus]} → ${REQUEST_STATUS_LABEL[e.toStatus]}`
                  : REQUEST_STATUS_LABEL[e.toStatus]}
                {e.note ? ` — ${e.note}` : ''}
              </li>
            ))}
          </ol>
          {!closed && (
            <>
              <label className="block text-gray-700">
                <span>Note / outcome</span>
                <textarea
                  className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
                  rows={3}
                  maxLength={2000}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                />
              </label>
              <div className="flex flex-wrap justify-end gap-2">
                {selected.status === 'OPEN' && (
                  <button
                    type="button"
                    disabled={saving}
                    onClick={() => act('IN_PROGRESS')}
                    className="px-3 py-1.5 rounded-lg border border-gray-300"
                  >
                    Start working on it
                  </button>
                )}
                <button
                  type="button"
                  disabled={saving || !note.trim()}
                  onClick={() => act(selected.status)}
                  className="px-3 py-1.5 rounded-lg border border-gray-300 disabled:opacity-50"
                >
                  Add note
                </button>
                <button
                  type="button"
                  disabled={saving}
                  onClick={() => act('REJECTED')}
                  className="px-3 py-1.5 rounded-lg border border-red-300 text-red-700"
                >
                  Refuse
                </button>
                <button
                  type="button"
                  disabled={saving}
                  onClick={() => act('COMPLETED')}
                  className="px-3 py-1.5 rounded-lg bg-emerald-600 text-white font-semibold"
                >
                  Mark completed
                </button>
              </div>
            </>
          )}
        </div>
      )}
    </div>
  );
};

export default PrivacyRequestsCard;
