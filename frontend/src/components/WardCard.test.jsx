import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import WardCard from './WardCard';

const actions = { onViewBeds: vi.fn(), onEdit: vi.fn() };

describe('WardCard staffing state', () => {
  it('renders the staffed state supplied by the ward API', () => {
    render(
      <WardCard ward={{ wardName: 'A', totalBeds: 2, bedPrice: 0, staffed: true }} {...actions} />
    );
    expect(screen.getByText('Staffed')).toBeInTheDocument();
  });

  it('makes absent incharge staffing visible rather than implying coverage', () => {
    render(
      <WardCard ward={{ wardName: 'A', totalBeds: 2, bedPrice: 0, staffed: false }} {...actions} />
    );
    expect(screen.getByText('No nurse in-charge assigned')).toBeInTheDocument();
  });

  it('marks a ward converted into a theatre and asks for no in-charge', () => {
    render(
      <WardCard
        ward={{
          wardId: 9,
          wardName: 'OT 1',
          totalBeds: 1,
          bedPrice: 0,
          staffed: true,
          theatre: true,
        }}
        {...actions}
        onSetIncharge={() => {}}
        inchargeOptions={[]}
      />
    );
    expect(screen.getByText('Operation theatre')).toBeInTheDocument();
    expect(screen.queryByText('No nurse in-charge assigned')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Nurse Incharge')).not.toBeInTheDocument();
  });
});
