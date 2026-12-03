/**
 * Readable text for status codes the API sends ("DISCHARGE_PLANNED" → "Discharge planned",
 * "IN_IPD" → "Moved to IPD"). Known codes get a written label; anything else is sentence-cased
 * so a raw SHOUTING_CODE never reaches the screen.
 */
const KNOWN = {
  IN_IPD: 'Moved to IPD',
  IPD: 'IPD',
  OPD: 'OPD',
  ICU: 'ICU',
  OT: 'OT',
  MALE: 'Male',
  FEMALE: 'Female',
  OTHER: 'Other',
  PENDING: 'Pending',
  PARTIAL: 'Part paid',
  PAID: 'Paid',
  CLOSED: 'Closed',
  CANCELLED: 'Cancelled',
  ADMITTED: 'Admitted',
  DISCHARGE_PLANNED: 'Discharge planned',
  DISCHARGED: 'Discharged',
  REGISTERED: 'Registered',
  ELECTIVE: 'Elective',
  EMERGENCY: 'Emergency',
  NEW: 'New',
  FOLLOW_UP: 'Follow-up',
  FOLLOWUP: 'Follow-up',
};

export const labelFor = (code) => {
  if (code == null || code === '') return '—';
  const key = String(code).trim().toUpperCase();
  if (KNOWN[key]) return KNOWN[key];
  const words = key.replace(/[_-]+/g, ' ').toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
};

/**
 * Bed codes are created as "<ward name>-B1". Next to the ward name that reads "General Ward A /
 * General Ward A-B1"; show just "B1" there, and the full code anywhere it stands alone.
 */
export const shortBedCode = (bedCode, wardName) => {
  if (!bedCode) return '';
  const prefix = wardName ? `${wardName}-` : '';
  return prefix && bedCode.startsWith(prefix) ? bedCode.slice(prefix.length) : bedCode;
};
