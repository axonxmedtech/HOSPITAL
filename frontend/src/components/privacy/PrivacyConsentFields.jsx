import React, { useEffect, useId, useState } from 'react';
import privacyService, { NOTICE_LANGUAGES, isMinor } from '../../services/privacyService';
import NoticeViewer from './NoticeViewer';

/**
 * The privacy-consent step of patient registration (DPDP). Controlled: `value` is
 * { status, givenBy, guardianName, guardianRelation, method, language }, `onChange(next)`.
 *
 * Reception shows or reads the notice in the patient's language, then records who consented, or
 * chooses "Emergency – take consent later" (never blocks care). Under 18 → guardian.
 * `allowPending` is false when recording consent later for an existing patient.
 */
const PrivacyConsentFields = ({
  value,
  onChange,
  dateOfBirth,
  error,
  allowPending = true,
  minor: minorOverride,
}) => {
  const id = useId();
  const v = value || {};
  const lang = v.language || 'EN';
  const minor = minorOverride === undefined ? isMinor(dateOfBirth) : minorOverride;
  const [notice, setNotice] = useState(null);
  const [showNotice, setShowNotice] = useState(false);

  useEffect(() => {
    let cancelled = false;
    privacyService
      .notice()
      .then((res) => {
        if (!cancelled) setNotice(res?.data || null);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  const set = (patch) => onChange({ language: lang, method: 'VERBAL', ...v, ...patch });
  let choice = '';
  if (v.status === 'PENDING') choice = 'PENDING';
  else if (v.status === 'GIVEN') choice = v.givenBy || '';

  const choose = (c) => {
    if (c === 'PENDING') set({ status: 'PENDING', givenBy: null });
    else set({ status: 'GIVEN', givenBy: c });
  };

  return (
    <fieldset className="border border-gray-200 rounded-xl p-4 space-y-3">
      <legend className="px-1 text-sm font-semibold text-gray-800">
        Privacy notice &amp; consent
      </legend>
      <div className="flex flex-wrap items-center gap-3 text-sm">
        <label htmlFor={`${id}-lang`} className="text-gray-700">
          Notice language
        </label>
        <select
          id={`${id}-lang`}
          className="border border-gray-300 rounded-lg px-2 py-1"
          value={lang}
          onChange={(e) => set({ language: e.target.value })}
        >
          {NOTICE_LANGUAGES.map((l) => (
            <option key={l.value} value={l.value}>
              {l.label}
            </option>
          ))}
        </select>
        <button
          type="button"
          className="text-sky-700 font-semibold hover:underline"
          onClick={() => setShowNotice((s) => !s)}
          aria-expanded={showNotice}
        >
          {showNotice ? 'Hide notice' : 'Show notice to patient'}
        </button>
        {notice && <span className="text-xs text-gray-500">version {notice.version}</span>}
      </div>
      {showNotice && <NoticeViewer notice={notice} lang={lang} />}

      <div role="radiogroup" aria-label="Privacy consent" className="space-y-1 text-sm">
        {!minor && (
          <label className="flex items-center gap-2">
            <input
              type="radio"
              name={`${id}-choice`}
              checked={choice === 'PATIENT'}
              onChange={() => choose('PATIENT')}
            />
            <span>Patient read / was explained the notice and consents</span>
          </label>
        )}
        <label className="flex items-center gap-2">
          <input
            type="radio"
            name={`${id}-choice`}
            checked={choice === 'GUARDIAN'}
            onChange={() => choose('GUARDIAN')}
          />
          <span>
            Parent / guardian consents for the patient{minor ? ' (patient is under 18)' : ''}
          </span>
        </label>
        {allowPending && (
          <label className="flex items-center gap-2">
            <input
              type="radio"
              name={`${id}-choice`}
              checked={choice === 'PENDING'}
              onChange={() => choose('PENDING')}
            />
            <span>Emergency – take consent later</span>
          </label>
        )}
      </div>

      {choice === 'GUARDIAN' && (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-sm">
          <label className="text-gray-700">
            <span>Guardian&apos;s name</span>
            <input
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
              value={v.guardianName || ''}
              maxLength={120}
              onChange={(e) => set({ guardianName: e.target.value })}
            />
          </label>
          <label className="text-gray-700">
            <span>Relationship</span>
            <input
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
              value={v.guardianRelation || ''}
              maxLength={60}
              placeholder="e.g. Mother, Father, Spouse"
              onChange={(e) => set({ guardianRelation: e.target.value })}
            />
          </label>
        </div>
      )}
      {v.status === 'GIVEN' && (
        <label className="flex items-center gap-2 text-sm text-gray-700">
          <input
            type="checkbox"
            checked={v.method === 'SIGNED_PAPER'}
            onChange={(e) => set({ method: e.target.checked ? 'SIGNED_PAPER' : 'VERBAL' })}
          />
          <span>Patient / guardian signed the printed consent slip</span>
        </label>
      )}
      {error && <p className="text-sm text-red-600">{error}</p>}
    </fieldset>
  );
};

export default PrivacyConsentFields;
