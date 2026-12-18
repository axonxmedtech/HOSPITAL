import { describe, expect, it } from 'vitest';
import { doseProblem, formatDuration, parseDose, parseDuration } from '../utils/medicineDose';

describe('medicine dose and duration', () => {
  it('requires a dose and a duration', () => {
    expect(doseProblem({ dosage: '', duration: '3 Days' })).toMatch(/dose/);
    expect(doseProblem({ dosage: '1/2 tablet', duration: '' })).toMatch(/days/);
    expect(doseProblem({ dosage: '1/2 tablet', duration: '3 Days' })).toBeNull();
  });

  it('understands fractional doses and other units', () => {
    expect(parseDose('1/2 tablet')).toEqual({ amount: '1/2', unit: 'tablet' });
    expect(parseDose('1 1/2 tablets')).toEqual({ amount: '1 1/2', unit: 'tablet' });
    expect(parseDose('5 ml')).toEqual({ amount: '5', unit: 'ml' });
    expect(parseDose('1 tab')).toEqual({ amount: '1', unit: 'tablet' });
  });

  it('writes durations people read', () => {
    expect(formatDuration('1', 'Days')).toBe('1 Day');
    expect(formatDuration('3', 'Days')).toBe('3 Days');
    expect(parseDuration('2 Weeks')).toEqual({ value: '2', unit: 'Weeks' });
  });
});
