import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverEarningsPage } from '@/modules/driver/DriverEarningsPage';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import { resetDriverSampleStore } from '@/services/driver/driverMockData';

function renderEarningsRoute() {
  return render(
    <MemoryRouter initialEntries={['/driver/earnings']}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route path="earnings" element={<DriverEarningsPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('Driver Phase 6 — Earnings Ledger & Trip History', () => {
  const originalOnLine = Object.getOwnPropertyDescriptor(
    window.navigator,
    'onLine'
  );
  const originalPermissions = Object.getOwnPropertyDescriptor(
    window.navigator,
    'permissions'
  );
  const originalGeolocation = Object.getOwnPropertyDescriptor(
    window.navigator,
    'geolocation'
  );

  beforeEach(() => {
    resetDriverSampleStore({ DEV: true });
    Object.defineProperty(window.navigator, 'onLine', {
      configurable: true,
      value: true,
    });
    Object.defineProperty(window.navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: vi.fn() },
    });
    Object.defineProperty(window.navigator, 'permissions', {
      configurable: true,
      value: {
        query: vi.fn().mockResolvedValue({ state: 'granted', onchange: null }),
      },
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
    if (originalOnLine) {
      Object.defineProperty(window.navigator, 'onLine', originalOnLine);
    }
    if (originalPermissions) {
      Object.defineProperty(
        window.navigator,
        'permissions',
        originalPermissions
      );
    }
    if (originalGeolocation) {
      Object.defineProperty(
        window.navigator,
        'geolocation',
        originalGeolocation
      );
    }
  });

  it('renders summary cards, signed INR ledger entries, and switches period filters', async () => {
    const user = userEvent.setup();
    renderEarningsRoute();

    expect(
      await screen.findByText(/Gross Trip Payouts/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/^Platform Commission$/)).toBeInTheDocument();
    expect(screen.getByText(/Net Earnings/i)).toBeInTheDocument();

    // Signed INR entries visible in All Time ledger (including Dec 22 withdrawal)
    expect(screen.getAllByText(/\+₹245\.00/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/-₹36\.75/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/-₹250\.00/i).length).toBeGreaterThan(0);

    // Switch to Today (last 24h) -> excludes Dec 22 withdrawal
    await user.click(screen.getByRole('button', { name: /^Today$/i }));
    await waitFor(() => {
      expect(screen.queryByText(/-₹250\.00/i)).not.toBeInTheDocument();
    });

    // Empty state when ledger returns []
    vi.spyOn(driverEarningsService, 'listEarningsLedger').mockResolvedValueOnce({
      data: [],
      isSampleData: true,
    });
    await user.click(screen.getByRole('button', { name: /^This Week$/i }));
    expect(
      await screen.findByText(/No ledger entries for this period/i)
    ).toBeInTheDocument();

    // Switch back to All Time
    await user.click(screen.getByRole('button', { name: /^All Time$/i }));
    expect(
      (await screen.findAllByText(/\+₹245\.00/i)).length
    ).toBeGreaterThan(0);
  });

  it('switches to Trip History tab, filters trips, and expands POD details', async () => {
    const user = userEvent.setup();
    renderEarningsRoute();

    const historyTab = await screen.findByRole('button', {
      name: /Trip History/i,
    });
    await user.click(historyTab);

    expect(
      await screen.findByText(/PM-BLR-2026-8790/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/PM-BLR-2026-8711/i)).toBeInTheDocument();

    // Expand POD details on first completed trip
    const detailButtons = screen.getAllByRole('button', {
      name: /View POD \/ Details/i,
    });
    await user.click(detailButtons[0]);
    expect(screen.getByText(/Arjun Kulkarni/i)).toBeInTheDocument();
    expect(screen.getByText(/^POD-8790-4419$/i)).toBeInTheDocument();

    // Filter by Cancelled by Driver
    await user.selectOptions(
      screen.getByLabelText(/Filter trip status/i),
      'CANCELLED_BY_DRIVER'
    );
    expect(
      screen.queryByText(/PM-BLR-2026-8790/i)
    ).not.toBeInTheDocument();
    expect(screen.getByText(/PM-BLR-2026-8711/i)).toBeInTheDocument();

    // Search query filtering
    await user.selectOptions(screen.getByLabelText(/Filter trip status/i), 'ALL');
    await user.type(
      screen.getByLabelText(/Search trip history/i),
      'Whitefield'
    );
    expect(screen.getByText(/PM-BLR-2026-8790/i)).toBeInTheDocument();
    expect(
      screen.queryByText(/PM-BLR-2026-8754/i)
    ).not.toBeInTheDocument();
  });

  it('shows API error banner and retries loading earnings', async () => {
    const user = userEvent.setup();
    const spy = vi
      .spyOn(driverEarningsService, 'getEarningsSummary')
      .mockRejectedValueOnce(new Error('Ledger service unavailable'));

    renderEarningsRoute();

    expect(
      await screen.findByText(/Ledger service unavailable/i)
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Retry/i }));

    await waitFor(() => {
      expect(screen.getByText(/Gross Trip Payouts/i)).toBeInTheDocument();
    });
    expect(spy).toHaveBeenCalledTimes(2);
  });
});
