import React, { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../context/ToastContext';
import legalService, { legalSlug } from '../../services/legalService';
import { extractApiError } from '../../utils/apiError';

const TYPES = [
  {
    value: 'TERMS_OF_SERVICE',
    label: 'Terms of Service',
    who: 'Facility admin signs for the facility',
  },
  {
    value: 'DATA_PROCESSING_AGREEMENT',
    label: 'Data Processing Agreement',
    who: 'Facility admin signs for the facility',
  },
  {
    value: 'ACCEPTABLE_USE_POLICY',
    label: 'Acceptable Use Policy',
    who: 'Facility admin signs for the facility',
  },
  {
    value: 'STAFF_TERMS',
    label: 'Staff Terms of Use and Confidentiality',
    who: 'Every staff login',
  },
  { value: 'PRIVACY_POLICY', label: 'Privacy Policy', who: 'Every staff login (also public)' },
  { value: 'SUB_PROCESSORS', label: 'Sub-processors', who: 'Public list, nobody signs' },
];

const STATUS_STYLE = {
  DRAFT: 'bg-amber-50 text-amber-800',
  PUBLISHED: 'bg-emerald-50 text-emerald-800',
  RETIRED: 'bg-gray-100 text-gray-600',
  DISCARDED: 'bg-gray-100 text-gray-400',
};

const emptyForm = {
  id: null,
  docType: 'TERMS_OF_SERVICE',
  title: '',
  content: '',
  changeSummary: '',
};

/**
 * LegalTab - Super Admin: write drafts of the platform's legal documents, publish them (the text is
 * then frozen; a change is a new version and everyone is asked to accept it), and see which
 * facilities have signed the current contract.
 */
const LegalTab = () => {
  const { success, error: toastError } = useToast();
  const [view, setView] = useState('documents');
  const [docs, setDocs] = useState([]);
  const [form, setForm] = useState(null);
  const [saving, setSaving] = useState(false);
  const [status, setStatus] = useState(null);
  const [statusPage, setStatusPage] = useState(0);

  const loadDocs = useCallback(async () => {
    try {
      const res = await legalService.listDocuments();
      setDocs(res?.data || []);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load documents'));
    }
  }, [toastError]);

  const loadStatus = useCallback(
    async (p) => {
      try {
        const res = await legalService.facilityStatus(p, 50);
        setStatus(res?.data || null);
      } catch (err) {
        toastError(extractApiError(err, 'Could not load facility status'));
      }
    },
    [toastError]
  );

  useEffect(() => {
    if (view === 'documents') loadDocs();
    else loadStatus(statusPage);
  }, [view, statusPage, loadDocs, loadStatus]);

  const save = async () => {
    setSaving(true);
    try {
      const payload = {
        docType: form.docType,
        title: form.title,
        content: form.content,
        changeSummary: form.changeSummary,
      };
      if (form.id) await legalService.updateDraft(form.id, payload);
      else await legalService.createDraft(payload);
      success('Draft saved');
      setForm(null);
      loadDocs();
    } catch (err) {
      toastError(extractApiError(err, 'Could not save the draft'));
    } finally {
      setSaving(false);
    }
  };

  const publish = async (d) => {
    const ok = globalThis.confirm(
      `Publish ${d.title} version ${d.version}?\n\nThe text is frozen once published. Everyone it applies to will be asked to accept it before they can save changes.\n\nMake sure your lawyer has approved this text.`
    );
    if (!ok) return;
    try {
      await legalService.publish(d.id);
      success('Published');
      loadDocs();
    } catch (err) {
      toastError(extractApiError(err, 'Could not publish'));
    }
  };

  const discard = async (d) => {
    if (!globalThis.confirm(`Discard the draft ${d.title} version ${d.version}?`)) return;
    try {
      await legalService.discard(d.id);
      loadDocs();
    } catch (err) {
      toastError(extractApiError(err, 'Could not discard'));
    }
  };

  const tabBtn = (id, label) => (
    <button
      type="button"
      onClick={() => setView(id)}
      className={`px-3 py-1.5 rounded-lg text-sm font-semibold ${
        view === id ? 'bg-blue-600 text-white' : 'bg-white border border-gray-300 text-gray-700'
      }`}
    >
      {label}
    </button>
  );

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap gap-2 items-center">
        {tabBtn('documents', 'Documents')}
        {tabBtn('status', 'Facility acceptance')}
        <a
          href="/legal"
          target="_blank"
          rel="noopener noreferrer"
          className="text-sm text-blue-700 underline ml-auto"
        >
          Public page
        </a>
      </div>

      {view === 'documents' && !form && (
        <div className="bg-white rounded-2xl border border-gray-200 p-4">
          <div className="flex justify-between items-center mb-3">
            <p className="text-sm text-gray-600">
              Drafts can be edited. Published text is frozen; publish a new version to change it.
            </p>
            <button
              type="button"
              onClick={() => setForm({ ...emptyForm })}
              className="px-3 py-1.5 rounded-lg bg-blue-600 text-white text-sm font-semibold"
            >
              New draft
            </button>
          </div>
          <div className="overflow-x-auto">
            <table className="min-w-full text-sm">
              <thead>
                <tr className="text-left text-gray-500 border-b">
                  <th className="py-2 pr-3">Document</th>
                  <th className="py-2 pr-3">Version</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 pr-3">Published</th>
                  <th className="py-2 pr-3" />
                </tr>
              </thead>
              <tbody>
                {docs.map((d) => (
                  <tr key={d.id} className="border-b last:border-0">
                    <td className="py-2 pr-3">
                      <div className="font-medium text-gray-900">{d.title}</div>
                      <div className="text-xs text-gray-500">
                        {TYPES.find((t) => t.value === d.docType)?.who}
                      </div>
                    </td>
                    <td className="py-2 pr-3">v{d.version}</td>
                    <td className="py-2 pr-3">
                      <span
                        className={`px-2 py-0.5 rounded text-xs font-semibold ${STATUS_STYLE[d.status] || ''}`}
                      >
                        {d.status}
                      </span>
                    </td>
                    <td className="py-2 pr-3 whitespace-nowrap">
                      {d.publishedAt ? new Date(d.publishedAt).toLocaleDateString('en-IN') : '—'}
                    </td>
                    <td className="py-2 pr-3 text-right whitespace-nowrap space-x-2">
                      {d.status === 'DRAFT' && (
                        <>
                          <button
                            type="button"
                            className="text-blue-700 hover:underline"
                            onClick={() =>
                              setForm({
                                id: d.id,
                                docType: d.docType,
                                title: d.title,
                                content: d.content,
                                changeSummary: d.changeSummary || '',
                              })
                            }
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            className="text-emerald-700 hover:underline"
                            onClick={() => publish(d)}
                          >
                            Publish
                          </button>
                          <button
                            type="button"
                            className="text-gray-500 hover:underline"
                            onClick={() => discard(d)}
                          >
                            Discard
                          </button>
                        </>
                      )}
                      {d.status === 'PUBLISHED' && (
                        <>
                          <a
                            href={`/legal/${legalSlug(d.docType)}`}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="text-blue-700 hover:underline"
                          >
                            View
                          </a>
                          <button
                            type="button"
                            className="text-blue-700 hover:underline"
                            onClick={() =>
                              setForm({
                                id: null,
                                docType: d.docType,
                                title: d.title,
                                content: d.content,
                                changeSummary: '',
                              })
                            }
                          >
                            New version
                          </button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
                {docs.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-6 text-center text-gray-500">
                      No documents yet. Drafts for your lawyer are in docs/legal/ in the repository.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {view === 'documents' && form && (
        <div className="bg-white rounded-2xl border border-gray-200 p-4 space-y-3">
          <h3 className="font-bold text-gray-900">{form.id ? 'Edit draft' : 'New draft'}</h3>
          <label className="block text-sm text-gray-700">
            <span>Document</span>
            <select
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
              value={form.docType}
              disabled={!!form.id}
              onChange={(e) => setForm({ ...form, docType: e.target.value })}
            >
              {TYPES.map((t) => (
                <option key={t.value} value={t.value}>
                  {t.label} — {t.who}
                </option>
              ))}
            </select>
          </label>
          <label className="block text-sm text-gray-700">
            <span>Title</span>
            <input
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
              value={form.title}
              maxLength={200}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
            />
          </label>
          <label className="block text-sm text-gray-700">
            <span>What changed (shown to users when they re-accept)</span>
            <input
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2"
              value={form.changeSummary}
              maxLength={500}
              onChange={(e) => setForm({ ...form, changeSummary: e.target.value })}
            />
          </label>
          <label className="block text-sm text-gray-700">
            <span>Text (plain text; blank lines separate paragraphs)</span>
            <textarea
              className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2 font-mono text-xs"
              rows={20}
              value={form.content}
              onChange={(e) => setForm({ ...form, content: e.target.value })}
            />
          </label>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setForm(null)}
              className="px-4 py-2 rounded-lg border border-gray-300"
            >
              Cancel
            </button>
            <button
              type="button"
              onClick={save}
              disabled={saving || !form.content.trim()}
              className="px-4 py-2 rounded-lg bg-blue-600 text-white font-semibold disabled:opacity-50"
            >
              {saving ? 'Saving…' : 'Save draft'}
            </button>
          </div>
        </div>
      )}

      {view === 'status' && status && (
        <div className="bg-white rounded-2xl border border-gray-200 p-4">
          {status.requiredDocuments?.length === 0 ? (
            <p className="text-sm text-gray-600">No facility contract is published yet.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full text-sm">
                <thead>
                  <tr className="text-left text-gray-500 border-b">
                    <th className="py-2 pr-3">Facility</th>
                    {status.requiredDocuments.map((d) => (
                      <th key={d.docType} className="py-2 pr-3">
                        {d.title} v{d.version}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {status.content.map((f) => (
                    <tr key={f.hospitalPublicId} className="border-b last:border-0">
                      <td className="py-2 pr-3">
                        <div className="font-medium text-gray-900">{f.name}</div>
                        <div className="text-xs text-gray-500">
                          {f.type}
                          {f.active === false ? ' · blocked' : ''}
                        </div>
                      </td>
                      {f.documents.map((d) => (
                        <td key={d.docType} className="py-2 pr-3">
                          {d.accepted ? (
                            <span className="text-emerald-700">
                              ✓ {d.signatoryName}
                              <span className="block text-xs text-gray-500">
                                {d.signatoryDesignation} ·{' '}
                                {new Date(d.acceptedAt).toLocaleDateString('en-IN')}
                              </span>
                            </span>
                          ) : (
                            <span className="text-amber-700">Pending</span>
                          )}
                        </td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {status.totalPages > 1 && (
            <div className="flex justify-end gap-2 mt-3">
              <button
                type="button"
                disabled={statusPage === 0}
                onClick={() => setStatusPage((p) => p - 1)}
                className="px-3 py-1 border rounded disabled:opacity-40"
              >
                Previous
              </button>
              <button
                type="button"
                disabled={statusPage + 1 >= status.totalPages}
                onClick={() => setStatusPage((p) => p + 1)}
                className="px-3 py-1 border rounded disabled:opacity-40"
              >
                Next
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export default LegalTab;
