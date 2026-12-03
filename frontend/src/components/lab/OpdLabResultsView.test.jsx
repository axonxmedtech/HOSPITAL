import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import apiClient from '../../services/apiService';
import hospitalService from '../../services/hospitalService';
import OpdLabResultsView from './OpdLabResultsView';

vi.mock('../../services/apiService', () => ({ default: { get: vi.fn() } }));
vi.mock('../../services/hospitalService', () => ({
  default: { recordOpdLabResult: vi.fn(), cancelOpdLabOrder: vi.fn() },
}));
const toast = { success: vi.fn(), error: vi.fn() };
vi.mock('../../context/ToastContext', () => ({ useToast: () => toast }));

const order = (over = {}) => ({
  publicId: 'lab-1',
  testName: 'CBC',
  status: 'ORDERED',
  orderedAt: '2026-11-28T10:00:00',
  doctorName: 'Dr Asha',
  patient: { publicId: 'p-1', name: 'Kavita Shinde', phone: '9800000000' },
  ...over,
});

const show = (props = {}) =>
  render(
    <MemoryRouter>
      <OpdLabResultsView {...props} />
    </MemoryRouter>
  );

beforeEach(() => {
  vi.clearAllMocks();
  apiClient.get.mockResolvedValue({
    data: { content: [order()], totalElements: 1, totalPages: 1 },
  });
});

describe('OPD lab results', () => {
  it('lists tests awaiting a result by default', async () => {
    show();
    expect(await screen.findByText('Kavita Shinde')).toBeInTheDocument();
    const [url, { params }] = apiClient.get.mock.calls[0];
    expect(url).toBe('/hospital/lab-orders');
    expect(params.view).toBe('PENDING');
  });

  it('records a result and shows it on the row', async () => {
    hospitalService.recordOpdLabResult.mockResolvedValue(
      order({ status: 'COMPLETED', resultText: 'Hb 13.2 g/dL', resultAt: '2026-11-29T09:00:00' })
    );
    show();
    await userEvent.click(await screen.findByRole('button', { name: 'Record result' }));
    await userEvent.type(screen.getByLabelText('Result'), ' Hb 13.2 g/dL ');
    await userEvent.click(screen.getByRole('button', { name: 'Save result' }));

    await waitFor(() =>
      expect(hospitalService.recordOpdLabResult).toHaveBeenCalledWith('lab-1', 'Hb 13.2 g/dL')
    );
    expect(await screen.findByText('Hb 13.2 g/dL')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Correct result' })).toBeInTheDocument();
  });

  it('refuses an empty result without calling the server', async () => {
    show();
    await userEvent.click(await screen.findByRole('button', { name: 'Record result' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save result' }));
    expect(toast.error).toHaveBeenCalledWith('Enter the result');
    expect(hospitalService.recordOpdLabResult).not.toHaveBeenCalled();
  });

  it('offers Cancel only to those allowed to cancel', async () => {
    const { unmount } = show();
    await screen.findByText('CBC');
    expect(screen.queryByRole('button', { name: 'Cancel test' })).toBeNull();
    unmount();

    show({ canCancel: true });
    expect(await screen.findByRole('button', { name: 'Cancel test' })).toBeInTheDocument();
  });
});
