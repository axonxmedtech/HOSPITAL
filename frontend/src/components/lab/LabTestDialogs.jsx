/**
 * The two small dialogs a lab test needs, wherever it was ordered (IPD investigations, OPD lab
 * results): record / correct the result, and cancel with a reason. The caller owns the state
 * and the save; these only render.
 */

function Shell({ label, title, children }) {
  return (
    <div className="fixed inset-0 bg-black bg-opacity-30 flex items-center justify-center z-50 px-4">
      <dialog
        open
        aria-modal="true"
        aria-label={label}
        className="relative m-0 border-0 text-gray-900 bg-white rounded-lg w-full max-w-md p-6"
      >
        <h3 className="text-lg font-semibold mb-3">{title}</h3>
        {children}
      </dialog>
    </div>
  );
}

/** value = { testName, text } */
export function LabResultDialog({ value, onChange, onClose, onSave, saving }) {
  return (
    <Shell label={`Result for ${value.testName}`} title={`Result — ${value.testName}`}>
      <textarea
        aria-label="Result"
        rows={5}
        maxLength={4000}
        value={value.text}
        onChange={(e) => onChange({ ...value, text: e.target.value })}
        className="w-full border p-2 rounded"
      />
      <div className="flex justify-end gap-3 mt-4">
        <button type="button" onClick={onClose} className="px-3 py-1.5 bg-gray-100 rounded">
          Cancel
        </button>
        <button
          type="button"
          disabled={saving}
          onClick={onSave}
          className="px-3 py-1.5 bg-emerald-600 text-white rounded disabled:opacity-60"
        >
          Save result
        </button>
      </div>
    </Shell>
  );
}

/** value = { testName, reason } */
export function LabCancelDialog({ value, onChange, onClose, onSave, saving }) {
  return (
    <Shell label={`Cancel ${value.testName}`} title={`Cancel ${value.testName}`}>
      <label htmlFor="lab-cancel-reason" className="block text-sm font-medium mb-1">
        Reason *
      </label>
      <input
        id="lab-cancel-reason"
        value={value.reason}
        maxLength={255}
        onChange={(e) => onChange({ ...value, reason: e.target.value })}
        className="w-full border p-2 rounded"
      />
      <div className="flex justify-end gap-3 mt-4">
        <button type="button" onClick={onClose} className="px-3 py-1.5 bg-gray-100 rounded">
          Keep test
        </button>
        <button
          type="button"
          disabled={saving}
          onClick={onSave}
          className="px-3 py-1.5 bg-red-600 text-white rounded disabled:opacity-60"
        >
          Cancel test
        </button>
      </div>
    </Shell>
  );
}
