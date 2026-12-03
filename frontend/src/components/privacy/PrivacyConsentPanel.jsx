import React, { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../context/ToastContext';
import privacyService, {
  NOTICE_LANGUAGES,
  consentChoiceError,
} from '../../services/privacyService';
import { extractApiError } from '../../utils/apiError';
import { printPdf } from '../../utils/printPdf';
import PrivacyConsentFields from './PrivacyConsentFields';

export const CONSENT_LABEL = {
  GIVEN: 'Consent given',
  PENDING: 'Consent pending',
  WITHDRAWN: 'Consent withdrawn',
  NOT_RECORDED: 'Consent not recorded',
};
export const CONSENT_TONE = {
  GIVEN: 'bg-emerald-50 text-emerald-800',
  PENDING: 'bg-amber-50 text-amber-800',
  WITHDRAWN: 'bg-red-50 text-red-700',
  NOT_RECORDED: 'bg-gray-100 text-gray-700',
};

const formatWhen = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleString('en-IN');
};

/**
 * A patient's privacy consent: current state, history, record consent (after an emergency or
 * for an old patient), withdraw, and print the notice + consent slip for signature.
 * `patientId` is the patient's public id (or numeric id); `dateOfBirth` drives the guardian rule.
 */

const NOTE_LABEL = { EMERGENCY: 'Emergency registration', APPOINTMENT: 'Booked by appointment' };

/** One history row in words: who gave consent, on which notice, how — or why it is pending. */
const consentDetail = (h) => {
  if (h.status !== 'GIVEN') return NOTE_LABEL[h.note] || h.note;
  const who = h.givenBy === 'GUARDIAN' ? `${h.guardianName} (${h.guardianRelation})` : 'Patient';
  const how = h.method === 'SIGNED_PAPER' ? 'signed slip' : 'explained verbally';
  return `${who} · notice v${h.noticeVersion} · ${h.language} · ${how}`;
};

const PrivacyConsentPanel = ({ patientId, dateOfBirth, onChanged }) => {
  const { success, error: toastError } = useToast();
  const [data, setData] = useState(null);
  const [mode, setMode] = useState(null); // 'record' | 'withdraw'
  const [choice, setChoice] = useState({ language: 'EN', method: 'VERBAL' });
  const [reason, setReason] = useState('');
  const [printLang, setPrintLang] = useState('EN');
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    try {
      const res = await privacyService.consent(patientId);
      setData(res?.data || null);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load privacy consent'));
    }
  }, [patientId, toastError]);

  useEffect(() => {
    if (patientId) load();
  }, [patientId, load]);

  const record = async () => {
    const msg = consentChoiceError(choice, dateOfBirth, {
      allowPending: false,
      minor: dateOfBirth ? undefined : !!data?.minor,
    });
    if (msg) {
      setFormError(msg);
      return;
    }
    setSaving(true);
    try {
      const res = await privacyService.recordConsent(patientId, choice);
      setData(res?.data || null);
      setMode(null);
      setFormError('');
      success('Consent recorded');
      onChanged?.();
    } catch (err) {
      setFormError(extractApiError(err, 'Could not record consent'));
    } finally {
      setSaving(false);
    }
  };

  const withdraw = async () => {
    if (reason.trim().length < 3) {
      setFormError('Enter the reason for withdrawal');
      return;
    }
    setSaving(true);
    try {
      const res = await privacyService.withdrawConsent(patientId, reason.trim());
      setData(res?.data || null);
      setMode(null);
      setReason('');
      setFormError('');
      success('Consent withdrawn');
      onChanged?.();
    } catch (err) {
      setFormError(extractApiError(err, 'Could not withdraw consent'));
    } finally {
      setSaving(false);
    }
  };

  const printSlip = async () => {
    const ok = await printPdf(privacyService.slipPath(patientId, printLang));
    if (!ok) toastError('Could not print the consent slip');
  };

  if (!data) return <p className="text-sm text-gray-500">Loading privacy consent…</p>;
  const status = data.status;

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2">
        <span className={`px-2 py-0.5 rounded text-xs font-semibold ${CONSENT_TONE[status] || ''}`}>
          {CONSENT_LABEL[status] || status}
        </span>
        {data.noticeUpdatedSinceConsent && (
          <span className="text-xs text-amber-800">
            The notice has changed since consent was given (now version {data.currentNoticeVersion}
            ).
          </span>
        )}
        {data.minor && <span className="text-xs text-gray-600">Under 18: guardian consents</span>}
      </div>

      <div className="flex flex-wrap items-center gap-2 print:hidden">
        {status !== 'GIVEN' || data.noticeUpdatedSinceConsent ? (
          <button
            type="button"
            onClick={() => {
              setMode('record');
              setFormError('');
            }}
            className="px-3 py-1.5 rounded-lg bg-sky-700 text-white text-sm font-semibold"
          >
            Record consent
          </button>
        ) : null}
        {status === 'GIVEN' && (
          <button
            type="button"
            onClick={() => {
              setMode('withdraw');
              setFormError('');
            }}
            className="px-3 py-1.5 rounded-lg border border-gray-300 text-sm"
          >
            Withdraw consent
          </button>
        )}
        <span className="flex items-center gap-1 text-sm">
          <select
            aria-label="Print language"
            className="border border-gray-300 rounded-lg px-2 py-1"
            value={printLang}
            onChange={(e) => setPrintLang(e.target.value)}
          >
            {NOTICE_LANGUAGES.map((l) => (
              <option key={l.value} value={l.value}>
                {l.label}
              </option>
            ))}
          </select>
          <button
            type="button"
            onClick={printSlip}
            className="text-sky-700 font-semibold hover:underline"
          >
            Print notice &amp; consent slip
          </button>
        </span>
      </div>

      {mode === 'record' && (
        <div className="space-y-2">
          <PrivacyConsentFields
            value={choice}
            onChange={setChoice}
            dateOfBirth={dateOfBirth}
            minor={dateOfBirth ? undefined : !!data?.minor}
            error={formError}
            allowPending={false}
          />
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setMode(null)}
              className="px-3 py-1.5 rounded-lg border"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={record}
              className="px-3 py-1.5 rounded-lg bg-sky-700 text-white font-semibold disabled:opacity-50"
            >
              Save consent
            </button>
          </div>
        </div>
      )}

      {mode === 'withdraw' && (
        <div className="space-y-2">
          <label className="block text-sm text-gray-700">
            <span>Reason for withdrawal</span>
            <input
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
              value={reason}
              maxLength={500}
              onChange={(e) => setReason(e.target.value)}
            />
          </label>
          <p className="text-xs text-gray-600">
            Records the law requires (treatment, bills) are kept. The withdrawal is noted on the
            patient.
          </p>
          {formError && <p className="text-sm text-red-600">{formError}</p>}
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setMode(null)}
              className="px-3 py-1.5 rounded-lg border"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={withdraw}
              className="px-3 py-1.5 rounded-lg bg-red-600 text-white font-semibold disabled:opacity-50"
            >
              Withdraw
            </button>
          </div>
        </div>
      )}

      {data.history?.length > 0 && (
        <table className="w-full text-sm">
          <thead>
            <tr className="text-left text-gray-500 border-b">
              <th className="py-1 pr-2">When</th>
              <th className="py-1 pr-2">Status</th>
              <th className="py-1 pr-2">Details</th>
              <th className="py-1 pr-2">Recorded by</th>
            </tr>
          </thead>
          <tbody>
            {data.history.map((h, i) => (
              <tr key={`${h.recordedAt}-${i}`} className="border-b last:border-0 align-top">
                <td className="py-1 pr-2 whitespace-nowrap">{formatWhen(h.recordedAt)}</td>
                <td className="py-1 pr-2">{CONSENT_LABEL[h.status] || h.status}</td>
                <td className="py-1 pr-2">{consentDetail(h)}</td>
                <td className="py-1 pr-2">{h.recordedBy}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  );
};

export default PrivacyConsentPanel;
