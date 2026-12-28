import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { BOOKING_STATUS, DRIVER_AVAILABILITY } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverActiveTripPage } from '@/modules/driver/DriverActiveTripPage';
import {
  TRIP_STAGES,
  canCancelTrip,
  getAllowedTransitions,
  getPrimaryNextTransition,
} from '@/modules/driver/utils/tripStateMachine';
import * as driverJobService from '@/services/driver/driverJobService';
import {
  getDriverSampleStore,
  resetDriverSampleStore,
} from '@/services/driver/driverMockData';

function renderActiveTripRoute() {
  return render(
    <MemoryRouter initialEntries={['/driver/active']}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route path="active" element={<DriverActiveTripPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('Driver Phase 5 — Active Trip Workflow & Proof of Delivery', () => {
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

  it('defines 6 trip stages and strictly gates transitions by serverAllowedTransitions', () => {
    expect(TRIP_STAGES).toHaveLength(6);

    expect(
      getAllowedTransitions(BOOKING_STATUS.DRIVER_ASSIGNED, undefined)
    ).toEqual([]);
    expect(
      getAllowedTransitions(BOOKING_STATUS.IN_TRANSIT, [
        BOOKING_STATUS.COMPLETED,
      ])
    ).toEqual([BOOKING_STATUS.COMPLETED]);

    const next = getPrimaryNextTransition(BOOKING_STATUS.IN_TRANSIT, [
      BOOKING_STATUS.COMPLETED,
    ]);
    expect(next?.requiresPod).toBe(true);
    expect(
      canCancelTrip(BOOKING_STATUS.IN_TRANSIT, [BOOKING_STATUS.COMPLETED])
    ).toBe(false);
  });

  it('renders empty state with CTA when no active trip exists', async () => {
    renderActiveTripRoute();

    expect(
      await screen.findByText(/No active delivery in progress/i)
    ).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: /Browse Job Offers/i })
    ).toHaveAttribute('href', '/driver/requests');
  });

  it('steps through all 6 stages, validates POD, and completes delivery', async () => {
    const user = userEvent.setup();
    await driverJobService.acceptJob('offer-blr-901', { env: { DEV: true } });

    renderActiveTripRoute();

    expect(
      await screen.findByText(/Active Two-Wheeler Trip/i)
    ).toBeInTheDocument();

    // Verify Google Maps external link exists (no fake embedded map)
    expect(
      screen.getAllByRole('link', { name: /Open in Google Maps/i })
    ).toHaveLength(2);

    // 1. Accepted -> Going to Pickup
    await user.click(
      screen.getByRole('button', { name: /Start Heading to Pickup/i })
    );
    // 2. Going to Pickup -> Arrived
    await user.click(
      await screen.findByRole('button', { name: /Mark Arrived at Pickup/i })
    );
    // 3. Arrived -> Picked Up (requires Pickup OTP 4821)
    await user.click(
      await screen.findByRole('button', { name: /Confirm Parcel Picked Up/i })
    );
    expect(
      await screen.findByText(/Enter the 4 to 6 digit Pickup Code/i)
    ).toBeInTheDocument();
    await user.type(
      screen.getByLabelText(/Sender Pickup Code/i),
      '4821'
    );
    await user.click(
      screen.getByRole('button', { name: /Confirm Parcel Picked Up/i })
    );
    // 4. Picked Up -> In Transit (Cancel Trip must no longer appear)
    await user.click(
      await screen.findByRole('button', { name: /Start Transit to Drop/i })
    );

    expect(
      await screen.findByText(/Proof of Delivery \(POD\)/i)
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /Cancel Trip/i })
    ).not.toBeInTheDocument();

    // Empty POD submission must fail validation
    await user.click(
      screen.getByRole('button', { name: /Submit POD & Mark Delivered/i })
    );
    expect(
      await screen.findByText(/Enter a handover reference or delivery OTP/i)
    ).toBeInTheDocument();

    // Fill handover reference, draw on signature pad, and confirm COD cash collection
    await user.type(
      screen.getByLabelText(/Delivery Code \(OTP\) \/ Handover Reference/i),
      'POD-9012-7741'
    );
    const canvas = screen.getByLabelText(/Recipient signature pad/i);
    fireEvent.pointerDown(canvas, { clientX: 20, clientY: 20, pointerId: 1 });
    fireEvent.pointerMove(canvas, { clientX: 80, clientY: 50, pointerId: 1 });
    fireEvent.pointerUp(canvas, { clientX: 80, clientY: 50, pointerId: 1 });

    await user.click(
      screen.getByRole('checkbox', { name: /collected ₹148\.00 in cash/i })
    );

    await user.click(
      screen.getByRole('button', { name: /Submit POD & Mark Delivered/i })
    );

    await waitFor(() => {
      expect(
        screen.getByText(/Delivery Completed — PM-BLR-2026-9012/i)
      ).toBeInTheDocument();
    });

    expect(getDriverSampleStore({ DEV: true }).profile.availabilityStatus).toBe(
      DRIVER_AVAILABILITY.ONLINE
    );
  });

  it('requires reason when cancelling a cancellable trip', async () => {
    const user = userEvent.setup();
    await driverJobService.acceptJob('offer-blr-901', { env: { DEV: true } });

    renderActiveTripRoute();

    await user.click(
      await screen.findByRole('button', { name: /Cancel Trip/i })
    );
    await user.click(
      screen.getByRole('button', { name: /Confirm Cancel Trip/i })
    );

    expect(
      await screen.findByText(/Please enter a reason before cancelling/i)
    ).toBeInTheDocument();

    await user.type(
      screen.getByLabelText(/Cancellation Reason/i),
      'Two-wheeler puncture near Indiranagar'
    );
    await user.click(
      screen.getByRole('button', { name: /Confirm Cancel Trip/i })
    );

    expect(
      await screen.findByText(/No active delivery in progress/i)
    ).toBeInTheDocument();
  });
});
