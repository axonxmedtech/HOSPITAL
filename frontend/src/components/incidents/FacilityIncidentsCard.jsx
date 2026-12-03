import React, { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../context/ToastContext';
import incidentService from '../../services/incidentService';
import { extractApiError } from '../../utils/apiError';
import IncidentRegister from './IncidentRegister';

const when = (iso) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleString('en-IN');
};

/**
 * Admin Settings → Security Incidents: security notices from AxonX (acknowledge each), and the
 * facility's own breach register (the facility reports to the Data Protection Board within 72 h).
 */
const FacilityIncidentsCard = () => {
  const { success, error: toastError } = useToast();
  const [notices, setNotices] = useState(null);

  const load = useCallback(async () => {
    try {
      const res = await incidentService.notices();
      setNotices(res?.data || null);
    } catch (err) {
      toastError(extractApiError(err, 'Could not load security notices'));
    }
  }, [toastError]);

  useEffect(() => {
    load();
  }, [load]);

  const ack = async (id) => {
    try {
      await incidentService.acknowledge(id);
      success('Acknowledged');
      load();
    } catch (err) {
      toastError(extractApiError(err, 'Could not acknowledge'));
    }
  };

  return (
    <div className="space-y-4">
      <div className="bg-white rounded-2xl border border-gray-200 p-6 space-y-3">
        <h2 className="text-lg font-bold text-gray-900">Security notices from AxonX</h2>
        {notices?.content?.length === 0 && (
          <p className="text-sm text-gray-500">
            No security notices. AxonX tells you here within 24 hours of any incident affecting your
            data.
          </p>
        )}
        {notices?.content?.map((n) => (
          <div
            key={n.id}
            className={`rounded-xl border p-3 text-sm ${n.acknowledgedAt ? 'border-gray-200' : 'border-red-300 bg-red-50'}`}
          >
            <div className="font-semibold text-gray-900">
              {n.title}{' '}
              <span className="text-xs font-normal text-gray-600">
                ({n.severity}, noticed {when(n.detectedAt)})
              </span>
            </div>
            <p className="whitespace-pre-wrap mt-1">{n.message}</p>
            <div className="mt-2 flex flex-wrap items-center justify-between gap-2 text-xs text-gray-600">
              <span>Sent {when(n.notifiedAt)}</span>
              {n.acknowledgedAt ? (
                <span>
                  Acknowledged {when(n.acknowledgedAt)} by {n.acknowledgedBy}
                </span>
              ) : (
                <button
                  type="button"
                  onClick={() => ack(n.id)}
                  className="px-3 py-1.5 rounded-lg bg-red-600 text-white font-semibold"
                >
                  Acknowledge
                </button>
              )}
            </div>
            {!n.acknowledgedAt && (
              <p className="mt-2 text-xs text-red-800">
                As the data fiduciary you may need to report this to the Data Protection Board
                within 72 hours and tell affected patients. Record it in your register below.
              </p>
            )}
          </div>
        ))}
      </div>
      <div className="bg-white rounded-2xl border border-gray-200 p-6 space-y-3">
        <h2 className="text-lg font-bold text-gray-900">Your breach register</h2>
        <p className="text-sm text-gray-600">
          Any incident involving your patients&apos; data — a lost file, a misdirected report,
          misuse by staff. If personal data is affected, report to the Data Protection Board within
          72 hours and tell the patients.
        </p>
        <IncidentRegister scope="facility" />
      </div>
    </div>
  );
};

export default FacilityIncidentsCard;
