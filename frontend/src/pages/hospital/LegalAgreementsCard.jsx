import React, { useCallback, useEffect, useState } from 'react';
import legalService, { legalSlug } from '../../services/legalService';
import { extractApiError } from '../../utils/apiError';

const formatWhen = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleString('en-IN');
};

/**
 * LegalAgreementsCard - admin Settings: the facility's record of every legal acceptance (the
 * contract the admin signed for the facility, and each staff member's own acceptance), with the
 * exact version and when. Printable as evidence.
 */
const LegalAgreementsCard = () => {
  const [rows, setRows] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const load = useCallback(async (p) => {
    setLoading(true);
    try {
      const res = await legalService.facilityRecord(p, 50);
      setRows(res?.data?.content || []);
      setTotalPages(res?.data?.totalPages || 0);
      setError('');
    } catch (err) {
      setError(extractApiError(err, 'Could not load the agreements.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load(page);
  }, [load, page]);

  return (
    <div className="bg-white rounded-2xl border border-gray-200 p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-gray-900">Legal &amp; Agreements</h2>
          <p className="text-sm text-gray-600 mt-1">
            Who accepted which version of the Terms, Data Processing Agreement and Privacy Policy,
            and when. Read the current documents at{' '}
            <a
              href="/legal"
              target="_blank"
              rel="noopener noreferrer"
              className="text-blue-700 underline"
            >
              /legal
            </a>
            .
          </p>
        </div>
        <button
          type="button"
          onClick={() => globalThis.print()}
          className="px-3 py-1.5 rounded-lg border border-gray-300 text-sm print:hidden"
        >
          Print
        </button>
      </div>

      {error && <p className="text-sm text-red-600 mt-4">{error}</p>}
      {loading && <p className="text-sm text-gray-500 mt-4">Loading…</p>}
      {!loading && !error && rows.length === 0 && (
        <p className="text-sm text-gray-600 mt-4">No acceptances recorded yet.</p>
      )}
      {rows.length > 0 && (
        <div className="overflow-x-auto mt-4">
          <table className="min-w-full text-sm">
            <thead>
              <tr className="text-left text-gray-500 border-b">
                <th className="py-2 pr-3">Document</th>
                <th className="py-2 pr-3">Accepted by</th>
                <th className="py-2 pr-3">On behalf of facility</th>
                <th className="py-2 pr-3">When</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((r, i) => (
                <tr
                  key={`${r.docType}-${r.version}-${r.userEmail}-${i}`}
                  className="border-b last:border-0"
                >
                  <td className="py-2 pr-3">
                    <a
                      href={`/legal/${legalSlug(r.docType)}`}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="text-blue-700 hover:underline"
                    >
                      {r.docLabel}
                    </a>{' '}
                    <span className="text-gray-500">v{r.version}</span>
                  </td>
                  <td className="py-2 pr-3">
                    {r.userEmail} <span className="text-gray-500">({r.userRole})</span>
                  </td>
                  <td className="py-2 pr-3">
                    {r.onBehalfOfFacility
                      ? `${r.signatoryName || ''}${r.signatoryDesignation ? `, ${r.signatoryDesignation}` : ''}`
                      : '—'}
                  </td>
                  <td className="py-2 pr-3 whitespace-nowrap">{formatWhen(r.acceptedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {totalPages > 1 && (
        <div className="flex justify-end gap-2 mt-3 print:hidden">
          <button
            type="button"
            disabled={page === 0}
            onClick={() => setPage((p) => p - 1)}
            className="px-3 py-1 border rounded disabled:opacity-40"
          >
            Previous
          </button>
          <span className="text-sm text-gray-600 self-center">
            {page + 1} / {totalPages}
          </span>
          <button
            type="button"
            disabled={page + 1 >= totalPages}
            onClick={() => setPage((p) => p + 1)}
            className="px-3 py-1 border rounded disabled:opacity-40"
          >
            Next
          </button>
        </div>
      )}
    </div>
  );
};

export default LegalAgreementsCard;
