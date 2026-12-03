import React, { useCallback, useEffect, useState } from 'react';
import privacyService from '../../services/privacyService';
import PrivacyConsentPanel, { CONSENT_LABEL } from './PrivacyConsentPanel';

/**
 * A non-blocking nudge at the next visit: when the chosen patient's privacy consent is pending,
 * not recorded or withdrawn, shows a one-line banner with "Record now". Renders nothing otherwise
 * (and nothing if the check fails — it must never get in the way of registering a visit).
 */
const ConsentReminder = ({ patientId, dateOfBirth }) => {
  const [status, setStatus] = useState(null);
  const [open, setOpen] = useState(false);

  const load = useCallback(async () => {
    if (!patientId) return;
    try {
      const res = await privacyService.consent(patientId);
      setStatus(res?.data?.needsAttention ? res.data.status : null);
    } catch {
      setStatus(null);
    }
  }, [patientId]);

  useEffect(() => {
    setStatus(null);
    setOpen(false);
    load();
  }, [load]);

  if (!status) return null;
  return (
    <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span>
          Privacy: {CONSENT_LABEL[status] || status}. Please take the patient&apos;s consent at this
          visit.
        </span>
        <button
          type="button"
          onClick={() => setOpen((o) => !o)}
          className="font-semibold text-amber-900 underline"
        >
          {open ? 'Close' : 'Record now'}
        </button>
      </div>
      {open && (
        <div className="mt-2 bg-white rounded-lg p-3">
          <PrivacyConsentPanel patientId={patientId} dateOfBirth={dateOfBirth} onChanged={load} />
        </div>
      )}
    </div>
  );
};

export default ConsentReminder;
