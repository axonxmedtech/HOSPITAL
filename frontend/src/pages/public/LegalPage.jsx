import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import legalService, { legalSlug } from '../../services/legalService';

const toType = (slug) =>
  String(slug || '')
    .toUpperCase()
    .replaceAll('-', '_');

const formatDate = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime())
    ? ''
    : d.toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' });
};

/**
 * LegalPage - public, no login. /legal lists the published documents; /legal/:type shows one
 * (the current published version). The text is shown as plain text, never as HTML.
 */
const LegalPage = () => {
  const { type } = useParams();
  const [index, setIndex] = useState([]);
  const [doc, setDoc] = useState(null);
  const [state, setState] = useState('loading');

  useEffect(() => {
    let cancelled = false;
    setState('loading');
    const run = async () => {
      try {
        const list = await legalService.publicIndex();
        if (!cancelled) setIndex(Array.isArray(list?.data) ? list.data : []);
        if (type) {
          const res = await legalService.publicDocument(toType(type));
          if (!cancelled) setDoc(res?.data || null);
        } else if (!cancelled) {
          setDoc(null);
        }
        if (!cancelled) setState('ready');
      } catch {
        if (!cancelled) setState(type ? 'missing' : 'ready');
      }
    };
    run();
    return () => {
      cancelled = true;
    };
  }, [type]);

  return (
    <div className="min-h-screen bg-gray-50">
      <header className="bg-white border-b border-gray-200 print:hidden">
        <div className="max-w-4xl mx-auto px-4 py-4 flex flex-wrap items-center justify-between gap-3">
          <Link to="/legal" className="text-lg font-bold text-gray-900">
            Legal
          </Link>
          <nav className="flex flex-wrap gap-3 text-sm">
            {index.map((d) => (
              <Link
                key={d.docType}
                to={`/legal/${legalSlug(d.docType)}`}
                className={
                  doc?.docType === d.docType
                    ? 'font-semibold text-blue-700'
                    : 'text-gray-600 hover:text-gray-900'
                }
              >
                {d.label}
              </Link>
            ))}
          </nav>
        </div>
      </header>

      <main className="max-w-4xl mx-auto px-4 py-8">
        {state === 'loading' && <p className="text-gray-500">Loading…</p>}
        {state === 'missing' && (
          <p className="text-gray-700">This document has not been published yet.</p>
        )}
        {state === 'ready' && !type && (
          <div className="space-y-3">
            <h1 className="text-2xl font-bold text-gray-900">Policies and agreements</h1>
            {index.length === 0 && <p className="text-gray-600">Nothing has been published yet.</p>}
            <ul className="list-disc pl-6 space-y-1">
              {index.map((d) => (
                <li key={d.docType}>
                  <Link
                    to={`/legal/${legalSlug(d.docType)}`}
                    className="text-blue-700 hover:underline"
                  >
                    {d.title}
                  </Link>{' '}
                  <span className="text-sm text-gray-500">
                    (version {d.version}, {formatDate(d.publishedAt)})
                  </span>
                </li>
              ))}
            </ul>
          </div>
        )}
        {state === 'ready' && doc && (
          <article className="bg-white rounded-2xl border border-gray-200 p-6">
            <h1 className="text-2xl font-bold text-gray-900">{doc.title}</h1>
            <p className="text-sm text-gray-500 mt-1">
              Version {doc.version} · effective {formatDate(doc.publishedAt)}
            </p>
            <div className="mt-6 whitespace-pre-wrap text-gray-800 leading-relaxed">
              {doc.content}
            </div>
            <button
              type="button"
              onClick={() => globalThis.print()}
              className="mt-6 px-4 py-2 rounded-lg border border-gray-300 text-sm print:hidden"
            >
              Print
            </button>
          </article>
        )}
      </main>
    </div>
  );
};

export default LegalPage;
