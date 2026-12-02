import React, { useEffect, useState } from 'react';
import apiClient from '../../services/apiService';

/**
 * Super Admin dashboard: AxonX incidents with a legal clock running or missed (CERT-In 6 h,
 * facilities 24 h). Super Admins get no in-app notifications, so this keeps the deadline in view.
 * Renders nothing when there is nothing to do or the check fails.
 */
const PlatformIncidentBanner = ({ onOpen }) => {
  const [att, setAtt] = useState(null);

  useEffect(() => {
    let cancelled = false;
    apiClient
      .get('/platform/incidents/attention')
      .then((r) => {
        if (!cancelled) setAtt(r?.data?.data || null);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  if (!att || (att.overdueDeadlines === 0 && att.pendingDeadlines === 0)) return null;
  const overdue = att.overdueDeadlines > 0;
  return (
    <div
      role="alert"
      className={`flex flex-wrap items-center justify-between gap-2 rounded-xl border px-4 py-3 text-sm ${
        overdue
          ? 'border-red-300 bg-red-50 text-red-900'
          : 'border-amber-300 bg-amber-50 text-amber-900'
      }`}
    >
      <span>
        {overdue
          ? `${att.overdueDeadlines} security incident deadline(s) missed (CERT-In 6 h / facilities 24 h).`
          : `${att.pendingDeadlines} security incident deadline(s) running.`}
      </span>
      <button type="button" onClick={onOpen} className="font-semibold underline">
        Open Incidents
      </button>
    </div>
  );
};

export default PlatformIncidentBanner;
