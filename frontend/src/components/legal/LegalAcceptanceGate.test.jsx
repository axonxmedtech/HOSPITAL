import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../../services/legalService', () => ({
  default: { pending: vi.fn(), accept: vi.fn() },
  LEGAL_REQUIRED_EVENT: 'hms:legal-acceptance-required',
  legalSlug: (t) => String(t).toLowerCase().replaceAll('_', '-'),
}));
vi.mock('../../services/authService', () => ({
  default: {
    getCurrentUser: vi.fn(),
    logout: vi.fn(),
    getLoginUrl: vi.fn(() => '/login/hospital'),
  },
}));

import authService from '../../services/authService';
import legalService from '../../services/legalService';
import LegalAcceptanceGate from './LegalAcceptanceGate';

const staffDocs = {
  data: {
    signatoryRequired: false,
    documents: [
      {
        id: 3,
        docType: 'STAFF_TERMS',
        title: 'Staff Terms',
        version: 1,
        content: 'Keep data confidential.',
      },
      {
        id: 4,
        docType: 'PRIVACY_POLICY',
        title: 'Privacy Policy',
        version: 2,
        content: 'We protect data.',
      },
    ],
  },
};

describe('LegalAcceptanceGate', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    authService.getCurrentUser.mockReturnValue({ role: 'DOCTOR', hospitalName: 'City Hospital' });
  });

  it('shows nothing when nothing is outstanding', async () => {
    legalService.pending.mockResolvedValue({ data: { documents: [], signatoryRequired: false } });
    render(<LegalAcceptanceGate />);
    await waitFor(() => expect(legalService.pending).toHaveBeenCalled());
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('never asks the Super Admin', async () => {
    authService.getCurrentUser.mockReturnValue({ role: 'SUPER_ADMIN' });
    render(<LegalAcceptanceGate />);
    expect(legalService.pending).not.toHaveBeenCalled();
  });

  it('staff must tick the box, then all shown documents are accepted', async () => {
    const user = userEvent.setup();
    legalService.pending
      .mockResolvedValueOnce(staffDocs)
      .mockResolvedValue({ data: { documents: [] } });
    legalService.accept.mockResolvedValue({ data: { recorded: 2 } });
    render(<LegalAcceptanceGate />);

    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    expect(screen.getByText('We protect data.')).toBeInTheDocument();
    const agree = screen.getByRole('button', { name: 'I agree' });
    expect(agree).toBeDisabled();
    expect(screen.queryByLabelText('Designation')).not.toBeInTheDocument();

    await user.click(screen.getByRole('checkbox'));
    await user.click(agree);

    expect(legalService.accept).toHaveBeenCalledWith({
      documentIds: [3, 4],
      agreed: true,
      signatoryName: null,
      signatoryDesignation: null,
    });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('an admin signing for the facility must give name and designation', async () => {
    const user = userEvent.setup();
    authService.getCurrentUser.mockReturnValue({
      role: 'HOSPITAL_ADMIN',
      hospitalName: 'City Hospital',
    });
    legalService.pending.mockResolvedValue({
      data: {
        signatoryRequired: true,
        documents: [
          {
            id: 1,
            docType: 'TERMS_OF_SERVICE',
            title: 'Terms',
            version: 1,
            content: 'T',
            onBehalfOfFacility: true,
          },
        ],
      },
    });
    legalService.accept.mockResolvedValue({ data: { recorded: 1 } });
    render(<LegalAcceptanceGate />);

    expect(await screen.findByText(/on behalf of City Hospital/)).toBeInTheDocument();
    await user.click(screen.getByRole('checkbox'));
    expect(screen.getByRole('button', { name: 'I agree' })).toBeDisabled();

    await user.type(screen.getByLabelText('Your full name'), 'Asha Rao');
    await user.type(screen.getByLabelText('Designation'), 'Director');
    await user.click(screen.getByRole('button', { name: 'I agree' }));

    expect(legalService.accept).toHaveBeenCalledWith(
      expect.objectContaining({
        documentIds: [1],
        signatoryName: 'Asha Rao',
        signatoryDesignation: 'Director',
      })
    );
  });

  it('re-opens when the server refuses a change with LEGAL_ACCEPTANCE_REQUIRED', async () => {
    legalService.pending
      .mockResolvedValueOnce({ data: { documents: [] } })
      .mockResolvedValue(staffDocs);
    render(<LegalAcceptanceGate />);
    await waitFor(() => expect(legalService.pending).toHaveBeenCalledTimes(1));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    act(() => {
      globalThis.dispatchEvent(new Event('hms:legal-acceptance-required'));
    });
    expect(await screen.findByRole('dialog')).toBeInTheDocument();
  });

  it('shows the server error and keeps the screen open', async () => {
    const user = userEvent.setup();
    legalService.pending.mockResolvedValue(staffDocs);
    legalService.accept.mockRejectedValue({
      response: { data: { error: 'A newer version may have been published.' } },
    });
    render(<LegalAcceptanceGate />);
    await user.click(await screen.findByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'I agree' }));
    expect(await screen.findByText(/newer version/)).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });
});
