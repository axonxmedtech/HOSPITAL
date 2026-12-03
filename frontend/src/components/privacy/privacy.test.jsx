import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../../services/apiService', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn() },
}));
vi.mock('../../utils/printPdf', () => ({ printPdf: vi.fn().mockResolvedValue(true) }));
// Stable like the real ToastContext (its callbacks never change identity).
const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
vi.mock('../../context/ToastContext', () => ({ useToast: () => toast }));

import apiClient from '../../services/apiService';
import { consentChoiceError } from '../../services/privacyService';
import { printPdf } from '../../utils/printPdf';
import ConsentReminder from './ConsentReminder';
import PrivacyConsentFields from './PrivacyConsentFields';
import PrivacyConsentPanel from './PrivacyConsentPanel';

const notice = {
  id: 1,
  version: 3,
  contentEn: 'English notice text',
  contentHi: 'हिंदी सूचना',
  contentMr: '',
};

const childDob = `${new Date().getFullYear() - 8}-01-01`;

const Harness = ({ dob, onValue }) => {
  const [v, setV] = useState({});
  return (
    <PrivacyConsentFields
      value={v}
      dateOfBirth={dob}
      onChange={(next) => {
        setV(next);
        onValue(next);
      }}
    />
  );
};

beforeEach(() => {
  vi.clearAllMocks();
  apiClient.get.mockImplementation((url) => {
    if (url === '/hospital/privacy/notice') return Promise.resolve({ data: { data: notice } });
    return Promise.reject(new Error('unexpected ' + url));
  });
});

describe('consentChoiceError', () => {
  it('requires a choice, allows emergency, and needs a guardian for children', () => {
    expect(consentChoiceError(undefined, '1990-01-01')).toMatch(/Emergency/);
    expect(consentChoiceError({ status: 'PENDING' }, childDob)).toBe('');
    expect(consentChoiceError({ status: 'PENDING' }, childDob, { allowPending: false })).not.toBe(
      ''
    );
    expect(consentChoiceError({ status: 'GIVEN', givenBy: 'PATIENT' }, '1990-01-01')).toBe('');
    expect(consentChoiceError({ status: 'GIVEN', givenBy: 'PATIENT' }, childDob)).toMatch(
      /under 18/
    );
    expect(
      consentChoiceError({ status: 'GIVEN', givenBy: 'GUARDIAN', guardianName: 'Asha' }, childDob)
    ).toMatch(/relationship/);
    expect(
      consentChoiceError(
        { status: 'GIVEN', givenBy: 'GUARDIAN', guardianName: 'Asha', guardianRelation: 'Mother' },
        childDob
      )
    ).toBe('');
  });
});

describe('PrivacyConsentFields', () => {
  it('shows the notice in the chosen language and records the patient choice', async () => {
    const user = userEvent.setup();
    const onValue = vi.fn();
    render(<Harness dob="1990-01-01" onValue={onValue} />);

    await user.selectOptions(screen.getByLabelText('Notice language'), 'HI');
    await user.click(screen.getByRole('button', { name: 'Show notice to patient' }));
    expect(await screen.findByText('हिंदी सूचना')).toBeInTheDocument();

    await user.click(screen.getByRole('radio', { name: /Patient read/ }));
    expect(onValue).toHaveBeenLastCalledWith(
      expect.objectContaining({
        status: 'GIVEN',
        givenBy: 'PATIENT',
        language: 'HI',
        method: 'VERBAL',
      })
    );
  });

  it('falls back to English when a language has no text', async () => {
    const user = userEvent.setup();
    render(<Harness dob="1990-01-01" onValue={vi.fn()} />);
    await user.selectOptions(screen.getByLabelText('Notice language'), 'MR');
    await user.click(screen.getByRole('button', { name: 'Show notice to patient' }));
    expect(await screen.findByText('English notice text')).toBeInTheDocument();
  });

  it('for a child offers only guardian consent (or emergency) and asks for guardian details', async () => {
    const user = userEvent.setup();
    render(<Harness dob={childDob} onValue={vi.fn()} />);
    expect(screen.queryByRole('radio', { name: /Patient read/ })).not.toBeInTheDocument();
    await user.click(screen.getByRole('radio', { name: /Parent \/ guardian/ }));
    expect(screen.getByLabelText("Guardian's name")).toBeInTheDocument();
    expect(screen.getByLabelText('Relationship')).toBeInTheDocument();
  });
});

describe('PrivacyConsentPanel', () => {
  it('records consent for a pending patient and prints the slip', async () => {
    const user = userEvent.setup();
    apiClient.get.mockImplementation((url) => {
      if (url === '/hospital/privacy/notice') return Promise.resolve({ data: { data: notice } });
      return Promise.resolve({
        data: {
          data: {
            status: 'PENDING',
            minor: false,
            needsAttention: true,
            currentNoticeVersion: 3,
            history: [
              {
                status: 'PENDING',
                note: 'EMERGENCY',
                recordedBy: 'desk@h',
                recordedAt: '2026-12-01T10:00:00',
              },
            ],
          },
        },
      });
    });
    apiClient.post.mockResolvedValue({
      data: { data: { status: 'GIVEN', needsAttention: false, history: [] } },
    });
    render(<PrivacyConsentPanel patientId="PAT-1" dateOfBirth="1990-01-01" />);

    expect((await screen.findAllByText('Consent pending')).length).toBeGreaterThan(0);
    expect(screen.getByText('Emergency registration')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Record consent' }));
    expect(screen.queryByRole('radio', { name: /Emergency/ })).not.toBeInTheDocument();
    await user.click(screen.getByRole('radio', { name: /Patient read/ }));
    await user.click(screen.getByRole('button', { name: 'Save consent' }));
    expect(apiClient.post).toHaveBeenCalledWith(
      '/hospital/patients/PAT-1/privacy-consent',
      expect.objectContaining({ status: 'GIVEN', givenBy: 'PATIENT' })
    );
    expect(await screen.findByText('Consent given')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Print language'), 'MR');
    await user.click(screen.getByRole('button', { name: /Print notice/ }));
    expect(printPdf).toHaveBeenCalledWith('/hospital/patients/PAT-1/privacy-consent/pdf?lang=MR');
  });

  it('withdrawal needs a reason', async () => {
    const user = userEvent.setup();
    apiClient.get.mockResolvedValue({
      data: {
        data: { status: 'GIVEN', needsAttention: false, currentNoticeVersion: 3, history: [] },
      },
    });
    apiClient.post.mockResolvedValue({
      data: { data: { status: 'WITHDRAWN', needsAttention: true, history: [] } },
    });
    render(<PrivacyConsentPanel patientId="PAT-1" />);
    await user.click(await screen.findByRole('button', { name: 'Withdraw consent' }));
    await user.click(screen.getByRole('button', { name: 'Withdraw' }));
    expect(screen.getByText(/Enter the reason/)).toBeInTheDocument();
    expect(apiClient.post).not.toHaveBeenCalled();
    await user.type(screen.getByLabelText('Reason for withdrawal'), 'Patient asked');
    await user.click(screen.getByRole('button', { name: 'Withdraw' }));
    expect(apiClient.post).toHaveBeenCalledWith(
      '/hospital/patients/PAT-1/privacy-consent/withdraw',
      {
        reason: 'Patient asked',
      }
    );
  });
});

describe('ConsentReminder', () => {
  it('nudges only when consent needs attention, and stays silent if the check fails', async () => {
    apiClient.get.mockResolvedValueOnce({
      data: { data: { status: 'NOT_RECORDED', needsAttention: true, history: [] } },
    });
    const { unmount } = render(<ConsentReminder patientId={42} />);
    expect(await screen.findByText(/Consent not recorded/)).toBeInTheDocument();
    unmount();

    apiClient.get.mockResolvedValueOnce({
      data: { data: { status: 'GIVEN', needsAttention: false } },
    });
    const second = render(<ConsentReminder patientId={43} />);
    await waitFor(() => expect(apiClient.get).toHaveBeenCalledTimes(2));
    expect(second.container).toBeEmptyDOMElement();
    second.unmount();

    apiClient.get.mockRejectedValueOnce(new Error('network'));
    const third = render(<ConsentReminder patientId={44} />);
    await waitFor(() => expect(apiClient.get).toHaveBeenCalledTimes(3));
    expect(third.container).toBeEmptyDOMElement();
  });
});
