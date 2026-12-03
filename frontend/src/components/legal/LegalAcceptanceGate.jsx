import React, { useCallback, useEffect, useState } from 'react';
import authService from '../../services/authService';
import legalService, { LEGAL_REQUIRED_EVENT, legalSlug } from '../../services/legalService';
import { extractApiError } from '../../utils/apiError';

/**
 * LegalAcceptanceGate - asks the signed-in staff user to accept the current legal documents.
 *
 * Opens after login when anything is outstanding, and again whenever the server refuses a change
 * with LEGAL_ACCEPTANCE_REQUIRED (a new version was published mid-session). The server is the
 * real gate (LegalAcceptanceGuardFilter); if loading fails here the screen stays out of the way.
 *
 * A facility admin signing a facility contract (Terms of Service, DPA, Acceptable Use) also
 * types their name and designation: they sign on behalf of the facility.
 */
const LegalAcceptanceGate = () => {
  const user = authService.getCurrentUser();
  const isTenantUser = !!user && user.role !== 'SUPER_ADMIN';
  const [docs, setDocs] = useState([]);
  const [signatoryRequired, setSignatoryRequired] = useState(false);
  const [agreed, setAgreed] = useState(false);
  const [name, setName] = useState('');
  const [designation, setDesignation] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    if (!isTenantUser) return;
    try {
      const res = await legalService.pending();
      const data = res?.data || {};
      setDocs(Array.isArray(data.documents) ? data.documents : []);
      setSignatoryRequired(!!data.signatoryRequired);
      setAgreed(false);
      setError('');
    } catch {
      // Stay out of the way: the server still refuses changes until accepted.
    }
  }, [isTenantUser]);

  useEffect(() => {
    load();
    const onRequired = () => load();
    globalThis.addEventListener(LEGAL_REQUIRED_EVENT, onRequired);
    return () => globalThis.removeEventListener(LEGAL_REQUIRED_EVENT, onRequired);
  }, [load]);

  if (!isTenantUser || docs.length === 0) return null;

  const signatoryMissing =
    signatoryRequired && (name.trim().length < 2 || designation.trim().length < 2);
  const canSubmit = agreed && !signatoryMissing && !saving;

  const submit = async () => {
    if (!canSubmit) return;
    setSaving(true);
    setError('');
    try {
      await legalService.accept({
        documentIds: docs.map((d) => d.id),
        agreed: true,
        signatoryName: signatoryRequired ? name.trim() : null,
        signatoryDesignation: signatoryRequired ? designation.trim() : null,
      });
      await load();
    } catch (err) {
      setError(extractApiError(err, 'Could not record your acceptance. Please try again.'));
    } finally {
      setSaving(false);
    }
  };

  const signOut = () => {
    const url = authService.getLoginUrl();
    authService.logout();
    globalThis.location.href = url;
  };

  return (
    <div
      className="fixed inset-0 z-[1000] bg-slate-900/60 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="legal-gate-title"
    >
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-3xl max-h-[92vh] flex flex-col">
        <div className="px-6 pt-6 pb-3 border-b border-gray-100">
          <h2 id="legal-gate-title" className="text-xl font-bold text-gray-900">
            Please review and accept to continue
          </h2>
          <p className="text-sm text-gray-600 mt-1">
            {signatoryRequired
              ? `As administrator you are accepting these on behalf of ${user?.hospitalName || 'your facility'}. `
              : ''}
            You can still view records, but saving changes is paused until you accept.
          </p>
        </div>

        <div className="overflow-y-auto px-6 py-4 space-y-5 flex-1">
          {docs.map((d) => (
            <section key={d.id} aria-label={d.title}>
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <h3 className="font-semibold text-gray-900">
                  {d.title}{' '}
                  <span className="text-xs font-normal text-gray-500">version {d.version}</span>
                </h3>
                <a
                  href={`/legal/${legalSlug(d.docType)}`}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-xs font-semibold text-blue-700 hover:underline"
                >
                  Open / print
                </a>
              </div>
              {d.changeSummary && (
                <p className="text-xs text-amber-800 bg-amber-50 rounded px-2 py-1 mt-1">
                  What changed: {d.changeSummary}
                </p>
              )}
              <div className="mt-2 max-h-56 overflow-y-auto whitespace-pre-wrap text-sm text-gray-700 border border-gray-200 rounded-lg p-3 bg-gray-50">
                {d.content}
              </div>
            </section>
          ))}

          {signatoryRequired && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="text-sm text-gray-700">
                <span>Your full name</span>
                <input
                  className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
                  value={name}
                  maxLength={120}
                  onChange={(e) => setName(e.target.value)}
                  autoComplete="name"
                />
              </label>
              <label className="text-sm text-gray-700">
                <span>Designation</span>
                <input
                  className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
                  value={designation}
                  maxLength={120}
                  placeholder="e.g. Director, Medical Superintendent"
                  onChange={(e) => setDesignation(e.target.value)}
                />
              </label>
            </div>
          )}
        </div>

        <div className="px-6 py-4 border-t border-gray-100 space-y-3">
          <label className="flex items-start gap-2 text-sm text-gray-800">
            <input
              type="checkbox"
              className="mt-1"
              checked={agreed}
              onChange={(e) => setAgreed(e.target.checked)}
            />
            <span>
              I have read and agree to the documents above
              {signatoryRequired
                ? ', and I am authorised to accept them on behalf of the facility.'
                : '.'}
            </span>
          </label>
          {error && <p className="text-sm text-red-600">{error}</p>}
          <div className="flex flex-wrap justify-end gap-2">
            <button
              type="button"
              onClick={signOut}
              className="px-4 py-2 rounded-lg border border-gray-300 text-gray-700 hover:bg-gray-50"
            >
              Sign out
            </button>
            <button
              type="button"
              onClick={submit}
              disabled={!canSubmit}
              className="px-4 py-2 rounded-lg bg-blue-600 text-white font-semibold disabled:opacity-50"
            >
              {saving ? 'Saving…' : 'I agree'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};

export default LegalAcceptanceGate;
