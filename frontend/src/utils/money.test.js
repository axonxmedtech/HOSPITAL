import { describe, expect, it } from 'vitest';
import { describeBalance, formatMoney } from './money';

describe('formatMoney', () => {
  it('groups digits the Indian way and keeps paise only when present', () => {
    expect(formatMoney(1000)).toBe('₹1,000');
    expect(formatMoney(150000.5)).toBe('₹1,50,000.5');
    expect(formatMoney(0)).toBe('₹0');
  });
  it('puts the minus sign before the rupee symbol', () => {
    expect(formatMoney(-3400)).toBe('−₹3,400');
  });
  it('shows a dash for a missing amount', () => {
    expect(formatMoney(null)).toBe('—');
    expect(formatMoney(undefined)).toBe('—');
  });
});

describe('describeBalance', () => {
  it('reads a negative balance as a credit to return, never "₹-3,400"', () => {
    expect(describeBalance(-3400)).toEqual({
      label: 'Credit (refund due)',
      text: '₹3,400 credit',
      tone: 'credit',
    });
  });
  it('reads a positive balance as money still due', () => {
    expect(describeBalance(600)).toMatchObject({ label: 'Balance due', text: '₹600' });
  });
});
