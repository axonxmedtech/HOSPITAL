/**
 * One way to show money everywhere: "₹1,000", "₹1,000.50", Indian digit grouping.
 * A negative amount is written "−₹500" (sign before the symbol), never "₹-500".
 */
export const formatMoney = (value, { dash = '—' } = {}) => {
  if (value == null || value === '' || Number.isNaN(Number(value))) return dash;
  const n = Number(value);
  const body = Math.abs(n).toLocaleString('en-IN', {
    minimumFractionDigits: 0,
    maximumFractionDigits: 2,
  });
  return n < 0 ? `−₹${body}` : `₹${body}`;
};

/**
 * A bill or patient balance in words. Positive = still to collect; negative = money held for the
 * patient (an advance beyond the bill), which is a credit / refund, not a "negative balance".
 */
export const describeBalance = (balance) => {
  const n = Number(balance) || 0;
  if (n > 0) return { label: 'Balance due', text: formatMoney(n), tone: 'due' };
  if (n < 0)
    return { label: 'Credit (refund due)', text: `${formatMoney(-n)} credit`, tone: 'credit' };
  return { label: 'Balance due', text: formatMoney(0), tone: 'settled' };
};
