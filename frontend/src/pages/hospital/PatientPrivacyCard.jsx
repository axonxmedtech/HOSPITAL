import React, { useCallback, useEffect, useState } from 'react';
import NoticeViewer from '../../components/privacy/NoticeViewer';
import { useToast } from '../../context/ToastContext';
import privacyService, { NOTICE_LANGUAGES } from '../../services/privacyService';
import { extractApiError } from '../../utils/apiError';

/**
 * Admin Settings → Patient Privacy (DPDP): the facility's grievance officer and its patient
 * privacy notice (English / Hindi / Marathi). Version 1 is the standard text, published
 * automatically; the admin opens a draft, edits, and publishes a new version (frozen once
 * published — consents point at the version they were given under).
 */
const PatientPrivacyCard = ({ officerOnly = false }) => {
  const { success, error: toastError } = useToast();
  const [officer, setOfficer] = useState({
    grievanceOfficerName: '',
    grievanceOfficerEmail: '',
    grievanceOfficerPhone: '',
  });
  const [versions, setVersions] = useState([]);
  const [draft, setDraft] = useState(null);
  const [lang, setLang] = useState('EN');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    try {
      // A standalone pharmacy sets only its grievance officer (printed on its invoices).
      const [s, v] = await Promise.all([
        privacyService.settings(),
        officerOnly ? Promise.resolve({ data: [] }) : privacyService.versions(),
      ]);
      const d = s?.data || {};
      setOfficer({
        grievanceOfficerName: d.grievanceOfficerName || '',
        grievanceOfficerEmail: d.grievanceOfficerEmail || '',
        grievanceOfficerPhone: d.grievanceOfficerPhone || '',
      });
      const list = v?.data || [];
      setVersions(list);
      setDraft(list.find((n) => n.status === 'DRAFT') || null);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load privacy settings'));
    }
  }, [toastError, officerOnly]);

  useEffect(() => {
    load();
  }, [load]);

  const published = versions.find((n) => n.status === 'PUBLISHED');

  const saveOfficer = async () => {
    setSaving(true);
    try {
      await privacyService.updateSettings(officer);
      success('Grievance officer saved. Open a new notice draft to include them in the notice.');
    } catch (err) {
      toastError(extractApiError(err, 'Could not save'));
    } finally {
      setSaving(false);
    }
  };

  const openDraft = async (fromTemplate) => {
    try {
      const res = await privacyService.openDraft(fromTemplate);
      setDraft(res?.data || null);
      load();
    } catch (err) {
      toastError(extractApiError(err, 'Could not open a draft'));
    }
  };

  const contentKey = lang === 'HI' ? 'contentHi' : lang === 'MR' ? 'contentMr' : 'contentEn';

  const saveDraft = async () => {
    setSaving(true);
    try {
      const res = await privacyService.updateDraft(draft.id, {
        contentEn: draft.contentEn || '',
        contentHi: draft.contentHi || '',
        contentMr: draft.contentMr || '',
        changeSummary: draft.changeSummary || '',
      });
      setDraft(res?.data || draft);
      success('Draft saved');
    } catch (err) {
      toastError(extractApiError(err, 'Could not save the draft'));
    } finally {
      setSaving(false);
    }
  };

  const publish = async () => {
    if (
      !globalThis.confirm(
        `Publish notice version ${draft.version}? New consents will be recorded against it. Patients who consented to an older version will be flagged at their next visit.`
      )
    )
      return;
    try {
      await saveDraft();
      await privacyService.publish(draft.id);
      success('Notice published');
      setDraft(null);
      load();
    } catch (err) {
      toastError(extractApiError(err, 'Could not publish'));
    }
  };

  const input = 'mt-1 w-full border border-gray-300 rounded-lg px-3 py-2';

  return (
    <div className="space-y-4">
      <div className="bg-white rounded-2xl border border-gray-200 p-6 space-y-3">
        <h2 className="text-lg font-bold text-gray-900">Grievance officer</h2>
        <p className="text-sm text-gray-600">
          {officerOnly
            ? 'The person customers contact about their data. Printed on every tax invoice.'
            : 'The person patients contact about their data. Shown in the patient privacy notice.'}
        </p>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-sm">
          <label className="text-gray-700">
            <span>Name</span>
            <input
              className={input}
              value={officer.grievanceOfficerName}
              maxLength={120}
              onChange={(e) => setOfficer({ ...officer, grievanceOfficerName: e.target.value })}
            />
          </label>
          <label className="text-gray-700">
            <span>Email</span>
            <input
              className={input}
              type="email"
              value={officer.grievanceOfficerEmail}
              maxLength={255}
              onChange={(e) => setOfficer({ ...officer, grievanceOfficerEmail: e.target.value })}
            />
          </label>
          <label className="text-gray-700">
            <span>Phone</span>
            <input
              className={input}
              value={officer.grievanceOfficerPhone}
              maxLength={30}
              onChange={(e) => setOfficer({ ...officer, grievanceOfficerPhone: e.target.value })}
            />
          </label>
        </div>
        <div className="flex justify-end">
          <button
            type="button"
            onClick={saveOfficer}
            disabled={saving}
            className="px-4 py-2 rounded-lg bg-blue-600 text-white font-semibold disabled:opacity-50"
          >
            Save
          </button>
        </div>
      </div>

      {!officerOnly && (
        <div className="bg-white rounded-2xl border border-gray-200 p-6 space-y-3">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div>
              <h2 className="text-lg font-bold text-gray-900">Patient privacy notice</h2>
              <p className="text-sm text-gray-600">
                Shown to every new patient at registration, in English, Hindi or Marathi.
                {published ? ` Current: version ${published.version}.` : ''}
              </p>
            </div>
            <select
              aria-label="Notice language"
              className="border border-gray-300 rounded-lg px-2 py-1 text-sm"
              value={lang}
              onChange={(e) => setLang(e.target.value)}
            >
              {NOTICE_LANGUAGES.map((l) => (
                <option key={l.value} value={l.value}>
                  {l.label}
                </option>
              ))}
            </select>
          </div>

          {!draft && (
            <>
              <NoticeViewer notice={published} lang={lang} className="max-h-80" />
              <div className="flex flex-wrap justify-end gap-2">
                <button
                  type="button"
                  onClick={() => openDraft(true)}
                  className="px-3 py-1.5 rounded-lg border border-gray-300 text-sm"
                >
                  New draft from standard text
                </button>
                <button
                  type="button"
                  onClick={() => openDraft(false)}
                  className="px-3 py-1.5 rounded-lg bg-blue-600 text-white text-sm font-semibold"
                >
                  Edit (new version)
                </button>
              </div>
            </>
          )}

          {draft && (
            <div className="space-y-2">
              <p className="text-sm text-amber-800 bg-amber-50 rounded px-2 py-1">
                Draft version {draft.version} — not shown to patients until you publish it.
              </p>
              <textarea
                aria-label={`Notice text (${lang})`}
                className={`${input} font-mono text-xs`}
                rows={18}
                value={draft[contentKey] || ''}
                onChange={(e) => setDraft({ ...draft, [contentKey]: e.target.value })}
              />
              <label className="block text-sm text-gray-700">
                <span>What changed</span>
                <input
                  className={input}
                  value={draft.changeSummary || ''}
                  maxLength={500}
                  onChange={(e) => setDraft({ ...draft, changeSummary: e.target.value })}
                />
              </label>
              <div className="flex flex-wrap justify-end gap-2">
                <button
                  type="button"
                  onClick={saveDraft}
                  disabled={saving}
                  className="px-3 py-1.5 rounded-lg border border-gray-300 text-sm"
                >
                  Save draft
                </button>
                <button
                  type="button"
                  onClick={publish}
                  disabled={saving}
                  className="px-3 py-1.5 rounded-lg bg-emerald-600 text-white text-sm font-semibold"
                >
                  Publish
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export default PatientPrivacyCard;
