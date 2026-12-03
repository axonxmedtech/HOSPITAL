import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../../services/apiService', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn() },
}));
const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
vi.mock('../../context/ToastContext', () => ({ useToast: () => toast }));

import PrivacyRequestsCard from '../../pages/hospital/PrivacyRequestsCard';
import apiClient from '../../services/apiService';
import PatientRightsPanel from './PatientRightsPanel';

const request = {
  id: 5,
  type: 'ERASURE',
  status: 'OPEN',
  patientName: 'Ravi Kumar',
  patientPublicId: 'PAT-9',
  requesterName: 'Ravi Kumar',
  requesterRelation: 'SELF',
  details: 'Delete my phone number',
  receivedAt: '2026-08-01T10:00:00',
  dueAt: '2026-10-30T10:00:00',
  overdue: true,
};

beforeEach(() => vi.clearAllMocks());

describe('PatientRightsPanel', () => {
  it('logs a nomination with the nominee details for the patient', async () => {
    const user = userEvent.setup();
    apiClient.get.mockResolvedValue({ data: { data: { requests: [], nominee: null } } });
    apiClient.post.mockResolvedValue({ data: { data: { id: 1 } } });
    render(<PatientRightsPanel patientId="PAT-9" patientName="Ravi Kumar" />);

    await user.click(await screen.findByRole('button', { name: 'Log a request' }));
    await user.selectOptions(screen.getByLabelText('Kind of request'), 'NOMINATION');
    await user.type(screen.getByLabelText('What is being asked'), 'Nominate my daughter');
    await user.click(screen.getByRole('button', { name: 'Log request' }));
    expect(screen.getByText(/nominee's name and relationship/)).toBeInTheDocument();
    expect(apiClient.post).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText("Nominee's name"), 'Priya');
    await user.type(screen.getByLabelText("Nominee's relationship"), 'Daughter');
    await user.click(screen.getByRole('button', { name: 'Log request' }));
    expect(apiClient.post).toHaveBeenCalledWith(
      '/hospital/privacy/requests',
      expect.objectContaining({
        patientId: 'PAT-9',
        type: 'NOMINATION',
        requesterName: 'Ravi Kumar',
        requesterRelation: 'SELF',
        nomineeName: 'Priya',
        nomineeRelation: 'Daughter',
      })
    );
  });

  it('shows the current nominee and overdue requests', async () => {
    apiClient.get.mockResolvedValue({
      data: { data: { requests: [request], nominee: { name: 'Priya', relation: 'Daughter' } } },
    });
    render(<PatientRightsPanel patientId="PAT-9" patientName="Ravi Kumar" />);
    expect(await screen.findByText('Priya (Daughter)')).toBeInTheDocument();
    expect(screen.getByText(/Overdue/)).toBeInTheDocument();
  });
});

describe('PrivacyRequestsCard', () => {
  it('lists the queue, and closing a request needs the outcome the server asks for', async () => {
    const user = userEvent.setup();
    apiClient.get.mockImplementation((url) => {
      if (url === '/hospital/privacy/requests/5')
        return Promise.resolve({ data: { data: { ...request, events: [] } } });
      return Promise.resolve({
        data: { data: { content: [request], totalPages: 1, openCount: 1, overdueCount: 1 } },
      });
    });
    apiClient.post.mockResolvedValue({
      data: {
        data: { ...request, status: 'REJECTED', resolution: 'Records kept by law', events: [] },
      },
    });
    render(<PrivacyRequestsCard />);

    expect(await screen.findByText(/1 open, 1 overdue/)).toBeInTheDocument();
    expect(screen.getByText(/\(overdue\)/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'View' }));
    const detail = await screen.findByLabelText('Request detail');
    expect(within(detail).getByText(/must be kept by law/)).toBeInTheDocument();

    await user.type(within(detail).getByLabelText('Note / outcome'), 'Records kept by law');
    await user.click(within(detail).getByRole('button', { name: 'Refuse' }));
    expect(apiClient.post).toHaveBeenCalledWith('/hospital/privacy/requests/5/status', {
      status: 'REJECTED',
      note: 'Records kept by law',
    });
    expect(await within(detail).findByText('Records kept by law')).toBeInTheDocument();
  });
});
