import { describe, expect, it, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Lozenge } from './Lozenge';
import { SeverityIcon } from './SeverityIcon';
import { ServiceHealthBadge } from './ServiceHealthBadge';
import { ErrorBanner } from './ErrorBanner';
import { IncidentsPage } from '../pages/IncidentsPage';

describe('InfraCare core UI components', () => {
  it('renders status and diagnostic classification lozenges in uppercase', () => {
    render(
      <div>
        <Lozenge value="AWAITING_APPROVAL" />
        <Lozenge value="OBSERVED" />
        <Lozenge value="LIKELY" />
        <Lozenge value="SUGGESTED" />
      </div>
    );
    expect(screen.getByText('AWAITING APPROVAL')).toBeInTheDocument();
    expect(screen.getByText('OBSERVED')).toBeInTheDocument();
    expect(screen.getByText('LIKELY')).toBeInTheDocument();
    expect(screen.getByText('SUGGESTED')).toBeInTheDocument();
  });

  it('renders accessible labels alongside severity icons (never colour alone)', () => {
    render(<SeverityIcon severity="CRITICAL" />);
    expect(screen.getByLabelText('Severity Critical')).toBeInTheDocument();
    expect(screen.getByText('Critical')).toBeInTheDocument();
  });

  it('renders service health states cleanly', () => {
    render(
      <div>
        <ServiceHealthBadge health="HEALTHY" />
        <ServiceHealthBadge health="UNAVAILABLE" />
        <ServiceHealthBadge health="MAINTENANCE" />
      </div>
    );
    expect(screen.getByText('HEALTHY')).toBeInTheDocument();
    expect(screen.getByText('UNAVAILABLE')).toBeInTheDocument();
    expect(screen.getByText('MAINTENANCE')).toBeInTheDocument();
  });

  it('renders explicit error banner with retry callback', () => {
    const onRetry = vi.fn();
    render(<ErrorBanner message="Network timeout" onRetry={onRetry} />);
    expect(screen.getByText('Network timeout')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Retry'));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it('renders empty state with Clear filters button when zero incidents returned', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: async () => ({ items: [], page: 0, size: 25, totalItems: 0, totalPages: 0 }),
      })
    );
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/incidents?status=OPEN']}>
          <IncidentsPage />
        </MemoryRouter>
      </QueryClientProvider>
    );
    expect(await screen.findByText('No incidents match these filters')).toBeInTheDocument();
  });
});
