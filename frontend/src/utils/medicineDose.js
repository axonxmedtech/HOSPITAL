/**
 * Dose and duration of one prescribed medicine, as structured fields instead of free text:
 * "Paracetamol — 1/2 tablet — Twice daily — 3 Days".
 *
 *  - Dose: how much per time, fractions included (1/2, 1 1/2), in the form's own unit (tablet,
 *    capsule, ml, drops, puff …).
 *  - Duration (required): a number of days, weeks or months.
 */

export const DOSE_AMOUNTS = ['1/4', '1/2', '3/4', '1', '1 1/2', '2', '2 1/2', '3', '4', '5', '10'];
export const DOSE_UNITS = [
  'tablet',
  'capsule',
  'ml',
  'drops',
  'puff',
  'sachet',
  'application',
  'injection',
  'unit',
];
export const DURATION_UNITS = ['Days', 'Weeks', 'Months'];

const num = (v) => {
  const n = Number(String(v ?? '').trim());
  return Number.isFinite(n) && n > 0;
};

/** Trimmed, with runs of spaces collapsed, so the patterns below need no open-ended `\s*`. */
const tidy = (text) =>
  String(text || '')
    .trim()
    .replace(/\s+/g, ' ');

const LEADING_AMOUNT = /^(?:\d+ \d+\/\d+|\d+\/\d+|\d+(?:\.\d+)?)/;
const DURATION_TEXT = /^(\d+) ?(days?|d|weeks?|w|months?|m)?$/i;
const SHORT_UNITS = { tab: 'tablet', cap: 'capsule' };
const DURATION_BY_LETTER = { w: 'Weeks', m: 'Months', d: 'Days' };

/** "1/2 tablet" → { amount: '1/2', unit: 'tablet' }. Anything else stays as written. */
export function parseDose(text) {
  const t = tidy(text);
  const m = LEADING_AMOUNT.exec(t);
  if (!m) return { amount: '', unit: 'tablet' };
  const unitText = t.slice(m[0].length).trim().toLowerCase().replace(/s$/, '');
  const unit =
    DOSE_UNITS.find((u) => u.replace(/s$/, '') === unitText) || SHORT_UNITS[unitText] || 'tablet';
  return { amount: m[0], unit };
}

/** "3 Days" → { value: '3', unit: 'Days' }. */
export function parseDuration(text) {
  const m = DURATION_TEXT.exec(tidy(text));
  if (!m) return { value: '', unit: 'Days' };
  const letter = (m[2] || 'd').toLowerCase()[0];
  return { value: m[1], unit: DURATION_BY_LETTER[letter] };
}

const plural = (n, word) => (Number(n) === 1 ? word.replace(/s$/, '') : word);

export const formatDose = (amount, unit) => (amount ? `${amount} ${unit}` : '');
export const formatDuration = (value, unit) =>
  num(value) ? `${value} ${plural(value, unit)}` : '';

/** What is missing before this medicine can be added, or null. */
export function doseProblem({ dosage, duration }) {
  if (!parseDose(dosage).amount) return 'Choose the dose (for example 1/2 tablet).';
  if (!parseDuration(duration).value) return 'Enter for how many days (or weeks) to take it.';
  return null;
}
