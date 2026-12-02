import React from 'react';
import Button from './Button';

const WardCard = ({
  ward,
  onViewBeds,
  onEdit,
  onDelete,
  deleting,
  inchargeOptions,
  onSetIncharge,
}) => {
  return (
    <div className="bg-white rounded-xl shadow p-4 flex flex-col justify-between">
      <div>
        <h3 className="text-lg font-semibold text-slate-800">{ward.wardName}</h3>
        <p className="text-sm text-slate-500">Beds: {ward.totalBeds}</p>
        <p className="text-sm text-slate-500">
          Price: ₹{ward.bedPrice}
          {Number(ward.nursingCharge) > 0 ? ` · Nursing: ₹${ward.nursingCharge}/day` : ''}
        </p>
        {ward.theatre ? (
          // A ward converted into an operation theatre: no inpatient beds, no ward in-charge.
          <p className="mt-2 inline-flex px-2 py-0.5 rounded-full text-xs font-semibold bg-indigo-50 text-indigo-700">
            Operation theatre
          </p>
        ) : (
          <p
            className={`mt-2 inline-flex px-2 py-0.5 rounded-full text-xs font-semibold ${ward.staffed ? 'bg-emerald-100 text-emerald-800' : 'bg-amber-100 text-amber-800'}`}
          >
            {ward.staffed ? 'Staffed' : 'No nurse in-charge assigned'}
          </p>
        )}
        {ward.floorNumber !== null && (
          <p className="text-sm text-slate-500">Floor: {ward.floorNumber}</p>
        )}
      </div>

      {onSetIncharge && !ward.theatre && (
        <div className="mt-3">
          <label
            htmlFor={`ward-incharge-${ward.wardId}`}
            className="block text-xs font-medium text-slate-500 mb-1"
          >
            Nurse Incharge
          </label>
          <select
            id={`ward-incharge-${ward.wardId}`}
            className="w-full border border-slate-300 rounded-lg px-2 py-1.5 text-sm text-slate-700 focus:ring-2 focus:ring-sky-500 focus:border-transparent outline-none"
            value={ward.inchargeNurseId || ''}
            onChange={(e) => onSetIncharge(ward, e.target.value ? Number(e.target.value) : null)}
          >
            <option value="">— No incharge assigned —</option>
            {(inchargeOptions || []).map((n) => (
              <option key={n.nurseProfileId} value={n.nurseProfileId}>
                {n.name}
              </option>
            ))}
          </select>
        </div>
      )}

      <div className="mt-4 flex gap-2">
        <Button variant="secondary" size="sm" onClick={() => onViewBeds(ward)}>
          View Beds
        </Button>
        <Button variant="secondary" size="sm" onClick={() => onEdit(ward)}>
          Edit
        </Button>
        {onDelete && (
          <Button variant="danger" size="sm" onClick={() => onDelete(ward)} disabled={deleting}>
            {deleting ? '...' : 'Delete'}
          </Button>
        )}
      </div>
    </div>
  );
};

export default WardCard;
