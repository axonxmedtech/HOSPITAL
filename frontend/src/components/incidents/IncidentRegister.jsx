import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useToast } from '../../context/ToastContext';
import incidentService, {
  DEADLINE_LABEL,
  DEADLINE_TONE,
  INCIDENT_STATUSES,
  SEVERITIES,
} from '../../services/incidentService';
import platformService from '../../services/platformService';
import { extractApiError } from '../../utils/apiError';

const when = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleString('en-IN');
};
/** "2026-12-02T14:30" for a datetime-local input, in local time. */
const localInput = (d = new Date()) => {
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
};
const input = 'mt-1 w-full border border-gray-300 rounded-lg px-3 py-2';

const VIEW_LABEL = { OPEN: 'Active', CLOSED: 'Closed', ALL: 'All' };

/** "CERT-In: due 2 Dec, 4:00 pm, done 2 Dec, 3:10 pm" for a deadline chip's tooltip. */
const deadlineTitle = (d) => {
  const done = d.doneAt ? `, done ${when(d.doneAt)}` : '';
  return `${d.label}: due ${when(d.dueAt)}${done}`;
};

const Deadlines = ({ deadlines }) =>
  deadlines?.length ? (
    <div className="flex flex-wrap gap-1">
      {deadlines.map((d) => (
        <span
          key={d.key}
          className={`px-2 py-0.5 rounded text-xs font-semibold ${DEADLINE_TONE[d.state] || ''}`}
          title={deadlineTitle(d)}
        >
          {d.label}: {DEADLINE_LABEL[d.state]}
          {d.state === 'PENDING' || d.state === 'OVERDUE' ? ` ${when(d.dueAt)}` : ''}
        </span>
      ))}
    </div>
  ) : null;

/** Platform only: pick the affected facilities and send each a notice. */
const NotifyFacilities = ({ incident, onDone }) => {
  const { success, error: toastError } = useToast();
  const [facilities, setFacilities] = useState([]);
  const [chosen, setChosen] = useState([]);
  const [filter, setFilter] = useState('');
  const [message, setMessage] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    platformService
      .getHospitals(0, 1000)
      .then((r) => setFacilities(r?.content || r?.data?.content || []))
      .catch(() => setFacilities([]));
  }, []);

  const shown = useMemo(
    () => facilities.filter((f) => f.name?.toLowerCase().includes(filter.trim().toLowerCase())),
    [facilities, filter]
  );
  const already = new Set((incident.notices || []).map((n) => n.facility));

  const send = async () => {
    setSaving(true);
    try {
      await incidentService.notifyFacilities(incident.id, chosen, message);
      success('Facilities notified');
      onDone();
    } catch (err) {
      toastError(extractApiError(err, 'Could not notify the facilities'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="border border-gray-200 rounded-xl p-3 space-y-2 text-sm">
      <h4 className="font-semibold">Tell affected facilities (within 24 hours)</h4>
      <input
        className={input}
        placeholder="Filter facilities"
        aria-label="Filter facilities"
        value={filter}
        onChange={(e) => setFilter(e.target.value)}
      />
      <div className="max-h-40 overflow-y-auto border rounded p-2 space-y-1">
        {shown.map((f) => (
          <label key={f.publicId} className="flex items-center gap-2">
            <input
              type="checkbox"
              disabled={already.has(f.name)}
              checked={chosen.includes(f.publicId)}
              onChange={(e) =>
                setChosen((c) =>
                  e.target.checked ? [...c, f.publicId] : c.filter((x) => x !== f.publicId)
                )
              }
            />
            {f.name}
            {already.has(f.name) ? (
              <span className="text-xs text-gray-500">(already told)</span>
            ) : null}
          </label>
        ))}
      </div>
      <textarea
        className={input}
        rows={3}
        aria-label="Message to facilities"
        placeholder="What happened, what data may be affected, what we have done, and what they should do."
        value={message}
        onChange={(e) => setMessage(e.target.value)}
      />
      <div className="flex justify-end">
        <button
          type="button"
          disabled={saving || chosen.length === 0 || message.trim().length < 10}
          onClick={send}
          className="px-3 py-1.5 rounded-lg bg-red-600 text-white font-semibold disabled:opacity-50"
        >
          Send notice to {chosen.length} facilit{chosen.length === 1 ? 'y' : 'ies'}
        </button>
      </div>
    </div>
  );
};

/**
 * The breach register. scope 'platform' (Super Admin: AxonX's own incidents, CERT-In 6 h and
 * facilities 24 h) or 'facility' (facility admin: its own incidents, Data Protection Board 72 h).
 */
const IncidentRegister = ({ scope }) => {
  const platform = scope === 'platform';
  const { success, error: toastError } = useToast();
  const [view, setView] = useState('OPEN');
  const [list, setList] = useState(null);
  const [form, setForm] = useState(null);
  const [selected, setSelected] = useState(null);
  const [edit, setEdit] = useState({});
  const [report, setReport] = useState(null);
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    try {
      const res = await incidentService.list(scope, view);
      setList(res?.data || null);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load incidents'));
    }
  }, [scope, view, toastError]);

  useEffect(() => {
    load();
  }, [load]);

  const open = async (id) => {
    try {
      const res = await incidentService.detail(scope, id);
      setSelected(res?.data || null);
      setEdit({});
      setReport(null);
      setNote('');
    } catch (err) {
      toastError(extractApiError(err, 'Could not open the incident'));
    }
  };

  const run = async (fn, msg) => {
    setSaving(true);
    try {
      const res = await fn();
      if (res?.data?.id) setSelected(res.data);
      if (msg) success(msg);
      load();
      return true;
    } catch (err) {
      toastError(extractApiError(err, 'Could not save'));
      return false;
    } finally {
      setSaving(false);
    }
  };

  const create = async () => {
    const ok = await run(
      () =>
        incidentService.create(scope, {
          ...form,
          detectedAt: form.detectedAt || null,
          affectedCount: form.affectedCount === '' ? null : Number(form.affectedCount),
        }),
      'Incident recorded — the clocks are running'
    );
    if (ok) setForm(null);
  };

  const reportKinds = platform
    ? [{ value: 'CERT_IN', label: 'Reported to CERT-In' }]
    : [
        { value: 'BOARD', label: 'Reported to the Data Protection Board' },
        { value: 'PRINCIPALS', label: 'Told the affected patients' },
      ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        {['OPEN', 'CLOSED', 'ALL'].map((v) => (
          <button
            key={v}
            type="button"
            onClick={() => setView(v)}
            className={`px-3 py-1.5 rounded-lg text-sm font-semibold ${
              view === v ? 'bg-sky-700 text-white' : 'bg-white border border-gray-300 text-gray-700'
            }`}
          >
            {VIEW_LABEL[v] || 'All'}
          </button>
        ))}
        {!form && (
          <button
            type="button"
            onClick={() =>
              setForm({
                title: '',
                description: '',
                severity: 'HIGH',
                detectedAt: localInput(),
                personalDataAffected: true,
                dataCategories: '',
                affectedCount: '',
                certInRequired: platform,
              })
            }
            className="ml-auto px-3 py-1.5 rounded-lg bg-red-600 text-white text-sm font-semibold"
          >
            Record an incident
          </button>
        )}
      </div>

      {form && (
        <div
          className="bg-white border border-red-200 rounded-2xl p-4 space-y-3 text-sm"
          aria-label="New incident"
        >
          <p className="text-gray-700">
            {platform
              ? 'Record it as soon as it is noticed: CERT-In must be told within 6 hours, affected facilities within 24 hours.'
              : 'Record it as soon as it is noticed: if patients’ data is affected, the Data Protection Board needs a detailed report within 72 hours and the patients must be told without delay.'}
          </p>
          <label className="block text-gray-700">
            <span>Short title</span>
            <input
              className={input}
              value={form.title}
              maxLength={200}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
            />
          </label>
          <label className="block text-gray-700">
            <span>What happened</span>
            <textarea
              className={input}
              rows={3}
              value={form.description}
              maxLength={4000}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
            />
          </label>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <label className="text-gray-700">
              <span>Severity</span>
              <select
                className={input}
                value={form.severity}
                onChange={(e) => setForm({ ...form, severity: e.target.value })}
              >
                {SEVERITIES.map((s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                ))}
              </select>
            </label>
            <label className="text-gray-700">
              <span>Noticed at</span>
              <input
                type="datetime-local"
                className={input}
                value={form.detectedAt}
                onChange={(e) => setForm({ ...form, detectedAt: e.target.value })}
              />
            </label>
            <label className="text-gray-700">
              <span>People affected (approx.)</span>
              <input
                type="number"
                min="0"
                className={input}
                value={form.affectedCount}
                onChange={(e) => setForm({ ...form, affectedCount: e.target.value })}
              />
            </label>
          </div>
          <label className="block text-gray-700">
            <span>Which data (e.g. names, phone numbers, prescriptions)</span>
            <input
              className={input}
              value={form.dataCategories}
              maxLength={500}
              onChange={(e) => setForm({ ...form, dataCategories: e.target.value })}
            />
          </label>
          <label className="flex items-center gap-2 text-gray-700">
            <input
              type="checkbox"
              checked={form.personalDataAffected}
              onChange={(e) => setForm({ ...form, personalDataAffected: e.target.checked })}
            />
            <span>Personal data may be affected</span>
          </label>
          {platform && (
            <label className="flex items-center gap-2 text-gray-700">
              <input
                type="checkbox"
                checked={form.certInRequired}
                onChange={(e) => setForm({ ...form, certInRequired: e.target.checked })}
              />
              <span>Cyber incident reportable to CERT-In</span>
            </label>
          )}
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
              onClick={create}
              className="px-3 py-1.5 rounded-lg bg-red-600 text-white font-semibold disabled:opacity-50"
            >
              Record incident
            </button>
          </div>
        </div>
      )}

      <div className="bg-white rounded-2xl border border-gray-200 p-4">
        {list?.content?.length === 0 && <p className="text-sm text-gray-500">No incidents.</p>}
        {list?.content?.length > 0 && (
          <ul className="divide-y">
            {list.content.map((i) => (
              <li key={i.id} className="py-2 flex flex-wrap items-start justify-between gap-2">
                <div className="space-y-1">
                  <div className="font-semibold text-gray-900">
                    {i.reference} · {i.title}{' '}
                    <span className="text-xs font-normal text-gray-500">
                      {i.severity} · {i.status} · noticed {when(i.detectedAt)}
                    </span>
                  </div>
                  <Deadlines deadlines={i.deadlines} />
                </div>
                <button
                  type="button"
                  className="text-sm text-blue-700 hover:underline"
                  onClick={() => open(i.id)}
                >
                  View
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>

      {selected && (
        <div
          className="bg-white rounded-2xl border border-gray-200 p-4 space-y-3 text-sm"
          aria-label="Incident detail"
        >
          <div className="flex flex-wrap justify-between gap-2">
            <h3 className="font-bold text-gray-900">
              {selected.reference} · {selected.title}
            </h3>
            <button
              type="button"
              className="text-gray-500 hover:underline"
              onClick={() => setSelected(null)}
            >
              Close
            </button>
          </div>
          <Deadlines deadlines={selected.deadlines} />
          <p className="whitespace-pre-wrap">{selected.description}</p>
          <p className="text-gray-600">
            {selected.severity} · {selected.status} · noticed {when(selected.detectedAt)}
            {selected.dataCategories ? ` · data: ${selected.dataCategories}` : ''}
            {selected.affectedCount != null ? ` · about ${selected.affectedCount} people` : ''}
          </p>
          {selected.certInReportedAt && (
            <p>
              CERT-In: reported {when(selected.certInReportedAt)} {selected.certInReference || ''}
            </p>
          )}
          {selected.boardReportedAt && (
            <p>
              Data Protection Board: reported {when(selected.boardReportedAt)}{' '}
              {selected.boardReference || ''}
            </p>
          )}
          {selected.principalsNotifiedAt && (
            <p>
              Patients told: {when(selected.principalsNotifiedAt)} {selected.principalsNote || ''}
            </p>
          )}
          {platform && selected.notices?.length > 0 && (
            <ul className="text-xs text-gray-700 list-disc pl-5">
              {selected.notices.map((n) => (
                <li key={n.id}>
                  {n.facility}: told {when(n.notifiedAt)}
                  {n.acknowledgedAt
                    ? `, acknowledged ${when(n.acknowledgedAt)}`
                    : ', not yet acknowledged'}
                </li>
              ))}
            </ul>
          )}

          {selected.status !== 'CLOSED' && (
            <div className="space-y-3 border-t pt-3">
              <div className="flex flex-wrap gap-2">
                {reportKinds.map((k) => (
                  <button
                    key={k.value}
                    type="button"
                    onClick={() =>
                      setReport({ kind: k.value, label: k.label, at: localInput(), reference: '' })
                    }
                    className="px-3 py-1.5 rounded-lg border border-gray-300"
                  >
                    {k.label}…
                  </button>
                ))}
              </div>
              {report && (
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 items-end">
                  <label className="text-gray-700">
                    <span>{report.label} at</span>
                    <input
                      type="datetime-local"
                      className={input}
                      value={report.at}
                      onChange={(e) => setReport({ ...report, at: e.target.value })}
                    />
                  </label>
                  <label className="text-gray-700">
                    <span>Reference / how</span>
                    <input
                      className={input}
                      value={report.reference}
                      onChange={(e) => setReport({ ...report, reference: e.target.value })}
                    />
                  </label>
                  <button
                    type="button"
                    disabled={saving}
                    onClick={async () => {
                      const ok = await run(
                        () => incidentService.report(scope, selected.id, report),
                        'Report recorded'
                      );
                      if (ok) setReport(null);
                    }}
                    className="px-3 py-2 rounded-lg bg-sky-700 text-white font-semibold"
                  >
                    Save
                  </button>
                </div>
              )}

              {platform && selected.personalDataAffected && (
                <NotifyFacilities incident={selected} onDone={() => open(selected.id)} />
              )}

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <label className="text-gray-700">
                  <span>Root cause</span>
                  <textarea
                    className={input}
                    rows={2}
                    defaultValue={selected.rootCause || ''}
                    onChange={(e) => setEdit({ ...edit, rootCause: e.target.value })}
                  />
                </label>
                <label className="text-gray-700">
                  <span>What was done</span>
                  <textarea
                    className={input}
                    rows={2}
                    defaultValue={selected.remediation || ''}
                    onChange={(e) => setEdit({ ...edit, remediation: e.target.value })}
                  />
                </label>
              </div>
              <div className="flex flex-wrap items-end gap-2">
                <label className="text-gray-700">
                  <span>Status</span>
                  <select
                    className={input}
                    value={edit.status || selected.status}
                    onChange={(e) => setEdit({ ...edit, status: e.target.value })}
                  >
                    {INCIDENT_STATUSES.slice(INCIDENT_STATUSES.indexOf(selected.status)).map(
                      (s) => (
                        <option key={s} value={s}>
                          {s}
                        </option>
                      )
                    )}
                  </select>
                </label>
                <button
                  type="button"
                  disabled={saving || Object.keys(edit).length === 0}
                  onClick={async () => {
                    const ok = await run(
                      () => incidentService.update(scope, selected.id, edit),
                      'Saved'
                    );
                    if (ok) setEdit({});
                  }}
                  className="px-3 py-2 rounded-lg bg-sky-700 text-white font-semibold disabled:opacity-50"
                >
                  Save changes
                </button>
              </div>
              <div className="flex gap-2 items-end">
                <label className="flex-1 text-gray-700">
                  <span>Add a note</span>
                  <input className={input} value={note} onChange={(e) => setNote(e.target.value)} />
                </label>
                <button
                  type="button"
                  disabled={saving || note.trim().length < 2}
                  onClick={async () => {
                    const ok = await run(() => incidentService.note(scope, selected.id, note));
                    if (ok) setNote('');
                  }}
                  className="px-3 py-2 rounded-lg border border-gray-300 disabled:opacity-50"
                >
                  Add
                </button>
              </div>
            </div>
          )}

          <ol className="text-xs text-gray-600 space-y-1 border-l-2 border-gray-200 pl-3">
            {(selected.events || []).map((e, idx) => (
              <li key={`${e.at}-${e.type}-${idx}`}>
                {when(e.at)} · {e.by} · {e.type.replaceAll('_', ' ').toLowerCase()}
                {e.note ? ` — ${e.note}` : ''}
              </li>
            ))}
          </ol>
        </div>
      )}
    </div>
  );
};

export default IncidentRegister;
