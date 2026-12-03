import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../../services/apiService', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn() },
}));
vi.mock('../../services/platformService', () => ({
  default: {
    getHospitals: vi.fn().mockResolvedValue({ content: [{ publicId: 'H-1', name: 'Sunrise' }] }),
  },
}));
const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
vi.mock('../../context/ToastContext', () => ({ useToast: () => toast }));

import apiClient from '../../services/apiService';
import FacilityIncidentsCard from './FacilityIncidentsCard';
import IncidentRegister from './IncidentRegister';

const incident = {
  id: 7,
  reference: 'INC-7',
  title: 'Leaked link',
  severity: 'HIGH',
  status: 'OPEN',
  detectedAt: '2026-12-02T08:00:00',
  personalDataAffected: true,
  description: 'A link was shared',
  deadlines: [
    { key: 'CERT_IN', label: 'Report to CERT-In', dueAt: '2026-12-02T14:00:00', state: 'OVERDUE' },
    {
      key: 'FACILITIES',
      label: 'Tell affected facilities',
      dueAt: '2026-12-03T08:00:00',
      state: 'PENDING',
    },
  ],
  events: [],
  notices: [],
};

beforeEach(() => vi.clearAllMocks());

describe('IncidentRegister (platform)', () => {
  it('shows the legal clocks and records a new incident', async () => {
    const user = userEvent.setup();
    apiClient.get.mockResolvedValue({ data: { data: { content: [incident], totalPages: 1 } } });
    apiClient.post.mockResolvedValue({ data: { data: incident } });
    render(<IncidentRegister scope="platform" />);

    expect(await screen.findByText(/Report to CERT-In: OVERDUE/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Record an incident' }));
    const form = screen.getByLabelText('New incident');
    await user.type(within(form).getByLabelText('Short title'), 'Leaked link');
    await user.type(within(form).getByLabelText('What happened'), 'A link was shared');
    expect(within(form).getByLabelText('Cyber incident reportable to CERT-In')).toBeChecked();
    await user.click(within(form).getByRole('button', { name: 'Record incident' }));
    expect(apiClient.post).toHaveBeenCalledWith(
      '/platform/incidents',
      expect.objectContaining({
        title: 'Leaked link',
        severity: 'HIGH',
        certInRequired: true,
        personalDataAffected: true,
      })
    );
  });

  it('notifies chosen facilities from an incident', async () => {
    const user = userEvent.setup();
    apiClient.get.mockImplementation((url) =>
      url === '/platform/incidents/7'
        ? Promise.resolve({ data: { data: incident } })
        : Promise.resolve({ data: { data: { content: [incident], totalPages: 1 } } })
    );
    apiClient.post.mockResolvedValue({ data: { data: incident } });
    render(<IncidentRegister scope="platform" />);
    await user.click(await screen.findByRole('button', { name: 'View' }));
    const detail = await screen.findByLabelText('Incident detail');
    await user.click(await within(detail).findByRole('checkbox', { name: /Sunrise/ }));
    await user.type(
      within(detail).getByLabelText('Message to facilities'),
      'Your patients contact data may be exposed.'
    );
    await user.click(within(detail).getByRole('button', { name: /Send notice to 1 facility/ }));
    expect(apiClient.post).toHaveBeenCalledWith('/platform/incidents/7/notify', {
      hospitalPublicIds: ['H-1'],
      message: 'Your patients contact data may be exposed.',
    });
  });
});

describe('FacilityIncidentsCard', () => {
  it('shows an unacknowledged notice and acknowledges it', async () => {
    const user = userEvent.setup();
    apiClient.get.mockImplementation((url) =>
      url === '/hospital/incidents/notices'
        ? Promise.resolve({
            data: {
              data: {
                content: [
                  {
                    id: 3,
                    title: 'Leaked link',
                    severity: 'HIGH',
                    message: 'Please review',
                    notifiedAt: '2026-12-02T10:00:00',
                  },
                ],
                unacknowledged: 1,
              },
            },
          })
        : Promise.resolve({ data: { data: { content: [], totalPages: 0 } } })
    );
    apiClient.post.mockResolvedValue({ data: { data: {} } });
    render(<FacilityIncidentsCard />);
    expect(await screen.findByText('Please review')).toBeInTheDocument();
    expect(screen.getByText(/within 72 hours/, { selector: 'p.text-xs' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Acknowledge' }));
    expect(apiClient.post).toHaveBeenCalledWith('/hospital/incidents/notices/3/acknowledge');
  });
});

describe('PlatformIncidentBanner', () => {
  it('warns about missed deadlines and stays silent when there are none', async () => {
    const { default: PlatformIncidentBanner } = await import('./PlatformIncidentBanner');
    const user = userEvent.setup();
    const onOpen = vi.fn();
    apiClient.get.mockResolvedValueOnce({
      data: { data: { overdueDeadlines: 2, pendingDeadlines: 1 } },
    });
    const { unmount } = render(<PlatformIncidentBanner onOpen={onOpen} />);
    expect(await screen.findByRole('alert')).toHaveTextContent(
      '2 security incident deadline(s) missed'
    );
    await user.click(screen.getByRole('button', { name: 'Open Incidents' }));
    expect(onOpen).toHaveBeenCalled();
    unmount();

    apiClient.get.mockResolvedValueOnce({
      data: { data: { overdueDeadlines: 0, pendingDeadlines: 0 } },
    });
    const quiet = render(<PlatformIncidentBanner onOpen={onOpen} />);
    await new Promise((r) => setTimeout(r, 0));
    expect(quiet.container).toBeEmptyDOMElement();
  });
});
