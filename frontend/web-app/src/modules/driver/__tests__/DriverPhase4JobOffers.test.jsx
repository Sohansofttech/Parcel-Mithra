import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVER_AVAILABILITY } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import { DriverJobDetailPage } from '@/modules/driver/DriverJobDetailPage';
import { OfferCountdownBadge } from '@/modules/driver/components/OfferCountdownBadge';
import * as driverJobService from '@/services/driver/driverJobService';
import {
  getDriverSampleStore,
  resetDriverSampleStore,
} from '@/services/driver/driverMockData';

function renderRequestsRoutes(initialEntry = '/driver/requests') {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route path="requests" element={<DriverRequestsPage />} />
          <Route path="requests/:jobId" element={<DriverJobDetailPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('Driver Phase 4 — Job Offers, Details, Accept/Decline & Expiry', () => {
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
    vi.useRealTimers();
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

  it('counts down OfferCountdownBadge and fires onExpire cleanly', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-24T12:00:00Z'));

    const onExpire = vi.fn();
    render(
      <OfferCountdownBadge
        expiresAt="2026-12-24T12:00:02Z"
        offerStatus="AVAILABLE"
        onExpire={onExpire}
      />
    );

    expect(screen.getByText(/Expires in 00:02/i)).toBeInTheDocument();

    act(() => {
      vi.advanceTimersByTime(2000);
    });

    expect(onExpire).toHaveBeenCalledTimes(1);
    expect(screen.getByText(/00:00 · Expired/i)).toBeInTheDocument();
  });

  it('shows Go Online banner and disables Accept when driver is OFFLINE', async () => {
    getDriverSampleStore({ DEV: true }).profile.availabilityStatus =
      DRIVER_AVAILABILITY.OFFLINE;

    renderRequestsRoutes('/driver/requests');

    expect(
      await screen.findByText(/Go Online to receive live delivery offers/i)
    ).toBeInTheDocument();

    const acceptButtons = screen.getAllByRole('button', {
      name: /Accept Job/i,
    });
    expect(acceptButtons.length).toBeGreaterThan(0);
    acceptButtons.forEach((btn) => expect(btn).toBeDisabled());
  });

  it('supports filtering, declining with modal reason, and accepting an offer', async () => {
    const user = userEvent.setup();
    renderRequestsRoutes('/driver/requests');

    expect(await screen.findByText(/PM-BLR-2026-9012/i)).toBeInTheDocument();

    // Decline the second available offer
    const declineButtons = screen.getAllByRole('button', { name: /^Decline$/i });
    await user.click(declineButtons[1]);

    expect(
      await screen.findByRole('dialog')
    ).toBeInTheDocument();
    await user.click(
      screen.getByRole('button', { name: /Confirm Decline/i })
    );

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    // Accept the remaining available offer
    const acceptButton = screen.getByRole('button', { name: /Accept Job/i });
    expect(acceptButton).toBeEnabled();
    await user.click(acceptButton);

    expect(
      await screen.findByText(/Accepted PM-BLR-2026-9012/i)
    ).toBeInTheDocument();

    // Switch to Accepted tab
    await user.click(
      screen.getByRole('button', { name: /Accepted \/ Assigned/i })
    );
    expect(screen.getByText(/^PM-BLR-2026-9012$/i)).toBeInTheDocument();
  });

  it('renders DriverJobDetailPage with full stop details, payout breakdown, and error handling', async () => {
    const user = userEvent.setup();
    vi.spyOn(driverJobService, 'acceptJob').mockRejectedValueOnce(
      new Error('Offer already claimed by another driver')
    );

    renderRequestsRoutes('/driver/requests/offer-blr-901');

    expect(
      await screen.findByText(/428, 100 Feet Road, Indiranagar/i)
    ).toBeInTheDocument();
    expect(
      screen.getByText(/Estimated Payout Breakdown/i)
    ).toBeInTheDocument();
    expect(
      screen.getByText(/Handle upright; collect ₹148 cash at handover/i)
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Accept Job/i }));
    expect(
      await screen.findByText(/Offer already claimed by another driver/i)
    ).toBeInTheDocument();
  });
});
