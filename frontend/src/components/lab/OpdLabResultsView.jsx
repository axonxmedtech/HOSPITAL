import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useToast } from '../../context/ToastContext';
import hospitalService from '../../services/hospitalService';
import { extractApiError } from '../../utils/apiError';
import { formatWhen } from '../../utils/date';
import HistoryRows from '../records/HistoryRows';
import { Pager } from '../records/IpdHistoryView';
import { patientFilePath } from '../records/patientFile';
import useHistoryList from '../records/useHistoryList';
import RecordsFilterBar from '../RecordsFilterBar';
import { LabCancelDialog, LabResultDialog } from './LabTestDialogs';

const VIEWS = [
  { id: 'PENDING', label: 'Awaiting result' },
  { id: 'COMPLETED', label: 'Result in' },
  { id: 'CANCELLED', label: 'Cancelled' },
  { id: 'ALL', label: 'All' },
];

const STATUS = {
  ORDERED: { label: 'Awaiting result', cls: 'bg-amber-50 text-amber-800 border-amber-200' },
  SAMPLE_COLLECTED: { label: 'Sample collected', cls: 'bg-sky-50 text-sky-800 border-sky-200' },
  COMPLETED: { label: 'Result in', cls: 'bg-emerald-50 text-emerald-800 border-emerald-200' },
  CANCELLED: { label: 'Cancelled', cls: 'bg-gray-100 text-gray-600 border-gray-200' },
};

/**
 * Lab tests the doctor advised at OPD consultations, for hospitals and clinics. The desk or the
 * doctor records the result when the report comes back (a correction keeps the old text in the
 * audit log); the doctor or admin may cancel a test. A doctor sees their own patients' tests —
 * the server decides. Results also print on the visit's case paper.
 */
export default function OpdLabResultsView({ canCancel = false }) {
  const navigate = useNavigate();
  const { success, error: toastError } = useToast();
  const { view, setView, range, setRange, search, setSearch, page, setPage, data, loading, error } =
    useHistoryList('/hospital/lab-orders', { defaultView: 'PENDING' });
  const [resultFor, setResultFor] = useState(null); // { publicId, testName, text }
  const [cancelFor, setCancelFor] = useState(null); // { publicId, testName, reason }
  const [saving, setSaving] = useState(false);
  // Saved rows shown at once, before the list refetches (the live refresh brings the rest).
  const [saved, setSaved] = useState({});
  const rows = (data.content || []).map((o) => saved[o.publicId] || o);

  const act = async (fn, okText, close) => {
    setSaving(true);
    try {
      const updated = await fn();
      if (updated?.publicId) {
        setSaved((m) => ({ ...m, [updated.publicId]: { ...m[updated.publicId], ...updated } }));
      }
      success(okText);
      close();
    } catch (err) {
      toastError(extractApiError(err, 'Could not save'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="p-4 space-y-4">
      <RecordsFilterBar
        views={VIEWS}
        view={view}
        onViewChange={setView}
        range={range}
        onRangeChange={setRange}
        dateLabel="Ordered on"
        search={search}
        onSearchChange={setSearch}
        searchPlaceholder="Search patient, phone, patient no. or test…"
      />
      <p className="text-xs text-gray-500">
        {data.totalElements ?? rows.length} test
        {(data.totalElements ?? rows.length) === 1 ? '' : 's'}
      </p>

      {error && (
        <div
          role="alert"
          className="text-sm text-red-700 bg-red-50 border border-red-200 rounded-lg p-3"
        >
          {error}
        </div>
      )}

      <div className="overflow-x-auto border border-gray-200 rounded-xl">
        <table className="w-full text-sm text-left">
          <thead className="bg-gray-50 text-gray-600">
            <tr>
              <th className="px-4 py-2">Patient</th>
              <th className="px-4 py-2">Test</th>
              <th className="px-4 py-2">Doctor</th>
              <th className="px-4 py-2">Ordered</th>
              <th className="px-4 py-2">Result</th>
              <th className="px-4 py-2">Status</th>
              <th className="px-4 py-2 sr-only">Actions</th>
            </tr>
          </thead>
          <tbody>
            <HistoryRows
              loading={loading}
              count={rows.length}
              colSpan={7}
              emptyText="No lab tests match these filters."
            >
              {rows.map((o) => {
                const st = STATUS[o.status] || STATUS.ORDERED;
                const open = o.status === 'ORDERED' || o.status === 'SAMPLE_COLLECTED';
                return (
                  <tr key={o.publicId} className="border-t border-gray-100 align-top">
                    <td className="px-4 py-2">
                      {o.patient ? (
                        <button
                          type="button"
                          onClick={() => navigate(patientFilePath(o.patient.publicId))}
                          className="text-sky-700 font-semibold hover:underline text-left"
                          title="Open patient file"
                        >
                          {o.patient.name}
                        </button>
                      ) : (
                        '—'
                      )}
                      {o.patient?.phone && (
                        <div className="text-xs text-gray-500">{o.patient.phone}</div>
                      )}
                    </td>
                    <td className="px-4 py-2 font-medium text-gray-900">{o.testName}</td>
                    <td className="px-4 py-2">{o.doctorName || '—'}</td>
                    <td className="px-4 py-2 whitespace-nowrap">{formatWhen(o.orderedAt)}</td>
                    <td className="px-4 py-2 max-w-xs">
                      {o.resultText ? (
                        <>
                          <div className="whitespace-pre-line">{o.resultText}</div>
                          <div className="text-xs text-gray-500 mt-0.5">
                            {formatWhen(o.resultAt)}
                          </div>
                        </>
                      ) : o.cancelReason ? (
                        <span className="text-xs text-gray-500">Cancelled: {o.cancelReason}</span>
                      ) : (
                        '—'
                      )}
                    </td>
                    <td className="px-4 py-2">
                      <span
                        className={`inline-block px-2 py-0.5 rounded-full border text-xs font-semibold ${st.cls}`}
                      >
                        {st.label}
                      </span>
                    </td>
                    <td className="px-4 py-2 text-right whitespace-nowrap space-x-3">
                      {o.status !== 'CANCELLED' && (
                        <button
                          type="button"
                          onClick={() =>
                            setResultFor({
                              publicId: o.publicId,
                              testName: o.testName,
                              text: o.resultText || '',
                            })
                          }
                          className="text-sm font-semibold text-emerald-700 hover:underline"
                        >
                          {o.resultText ? 'Correct result' : 'Record result'}
                        </button>
                      )}
                      {canCancel && open && (
                        <button
                          type="button"
                          onClick={() =>
                            setCancelFor({ publicId: o.publicId, testName: o.testName, reason: '' })
                          }
                          className="text-sm font-semibold text-red-700 hover:underline"
                        >
                          Cancel test
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </HistoryRows>
          </tbody>
        </table>
      </div>

      <Pager page={page} totalPages={data.totalPages || 0} onPage={setPage} />

      {resultFor && (
        <LabResultDialog
          value={resultFor}
          onChange={setResultFor}
          onClose={() => setResultFor(null)}
          saving={saving}
          onSave={() => {
            if (!resultFor.text.trim()) return toastError('Enter the result');
            return act(
              () => hospitalService.recordOpdLabResult(resultFor.publicId, resultFor.text.trim()),
              'Result saved',
              () => setResultFor(null)
            );
          }}
        />
      )}

      {cancelFor && (
        <LabCancelDialog
          value={cancelFor}
          onChange={setCancelFor}
          onClose={() => setCancelFor(null)}
          saving={saving}
          onSave={() => {
            if (!cancelFor.reason.trim()) return toastError('Enter why the test is cancelled');
            return act(
              () => hospitalService.cancelOpdLabOrder(cancelFor.publicId, cancelFor.reason.trim()),
              'Test cancelled',
              () => setCancelFor(null)
            );
          }}
        />
      )}
    </div>
  );
}
