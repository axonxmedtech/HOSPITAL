import { describe, expect, it } from 'vitest';
import { labelFor } from './labels';

describe('labelFor', () => {
  it('uses the written label for known codes', () => {
    expect(labelFor('IN_IPD')).toBe('Moved to IPD');
    expect(labelFor('MALE')).toBe('Male');
    expect(labelFor('PARTIAL')).toBe('Part paid');
  });
  it('sentence-cases anything else and handles empties', () => {
    expect(labelFor('FORM_PENDING')).toBe('Form pending');
    expect(labelFor(null)).toBe('—');
  });
});

describe('shortBedCode', () => {
  it('drops the ward name the bed code repeats', async () => {
    const { shortBedCode } = await import('./labels');
    expect(shortBedCode('General Ward A-B1', 'General Ward A')).toBe('B1');
    expect(shortBedCode('ICU-7', 'General Ward A')).toBe('ICU-7');
    expect(shortBedCode('B3', null)).toBe('B3');
  });
});
