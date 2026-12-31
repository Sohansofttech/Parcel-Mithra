import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';

function renderDashboard(initialEntry = '/driver') {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route index element={<DriverHomePage />} />
          <Route path="requests" element={<DriverRequestsPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('DriverAvailabilityAndOffline integration checks', () => {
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

  let profileState;

  beforeEach(() => {
    profileState = {
      id: 'drv-1',
      fullName: 'Karthik Gowda',
      operatingCity: 'Bengaluru',
      kycStatus: KYC_STATUS.APPROVED,
      availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
      serviceAreas: ['Indiranagar', 'Koramangala'],
      serviceRadiusKm: 8,
      ratingAvg: 4.86,
      completedTripsCount: 14,
      cashDueInr: 0,
      cashDueLimitInr: 1500,
    };

    vi.spyOn(driverProfileService, 'getProfile').mockImplementation(async () => ({
      data: { ...profileState },
      isSampleData: false,
    }));
    vi.spyOn(driverProfileService, 'updateAvailability').mockImplementation(async (status) => {
      profileState = { ...profileState, availabilityStatus: status };
      return { data: { ...profileState }, isSampleData: false };
    });
    vi.spyOn(driverProfileService, 'updateServiceAreas').mockImplementation(async (payload) => {
      profileState = {
        ...profileState,
        serviceAreas: [...payload.serviceAreas],
        serviceRadiusKm: payload.serviceRadiusKm,
      };
      return { data: { ...profileState }, isSampleData: false };
    });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: null,
      isSampleData: false,
    });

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

  it('toggles availability and updates service areas without rendering SAMPLE DATA text', async () => {
    const user = userEvent.setup();
    renderDashboard();

    await user.click(
      await screen.findByRole('button', { name: /Go Offline/i })
    );
    expect(screen.queryByText(/SAMPLE DATA/i)).not.toBeInTheDocument();
    expect(
      await screen.findByRole('button', { name: /Go Online/i })
    ).toBeInTheDocument();
    expect(profileState.availabilityStatus).toBe(DRIVER_AVAILABILITY.OFFLINE);

    await user.click(screen.getByRole('button', { name: /Malleswaram/i }));
    await user.click(screen.getByRole('button', { name: /5 km/i }));
    await user.click(
      screen.getByRole('button', { name: /Save Service Areas/i })
    );

    expect(
      await screen.findByText(/Preferred service areas and pickup radius saved/i)
    ).toBeInTheDocument();
    expect(profileState.serviceAreas).toContain('Malleswaram');
  });

  it('renders offline banner and location-denied banner when offline and geolocation denied', async () => {
    Object.defineProperty(window.navigator, 'onLine', {
      configurable: true,
      value: false,
    });
    Object.defineProperty(window.navigator, 'permissions', {
      configurable: true,
      value: {
        query: vi.fn().mockResolvedValue({ state: 'denied', onchange: null }),
      },
    });

    renderDashboard();

    expect(await screen.findByText(/You are offline/i)).toBeInTheDocument();
    expect(
      await screen.findByText(/Location permission denied/i)
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('button', { name: /Go Offline/i })
    ).toBeDisabled();
  });

  it('forces Offline display and blocks job acceptance when KYC is pending even if API returns ONLINE', async () => {
    profileState = {
      ...profileState,
      kycStatus: KYC_STATUS.PENDING,
      availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
    };
    vi.spyOn(driverJobService, 'listJobOffers').mockResolvedValue({
      data: [
        {
          id: 'job-pending-kyc-1',
          bookingNumber: 'PM-DEMO-901',
          offerStatus: 'AVAILABLE',
          paymentMethod: 'CASH_ON_DELIVERY',
          estimatedFareInr: 140,
          estimatedPayoutInr: 119,
          collectCashInr: 140,
          estimatedDistanceKm: 4.5,
          estimatedDurationMin: 18,
          estimatedWeightKg: 3,
          goodsDescription: 'Documents',
          pickupArea: 'Indiranagar',
          dropArea: 'Koramangala',
          expiresAt: new Date(Date.now() + 3600_000).toISOString(),
        },
      ],
      isSampleData: false,
    });

    renderDashboard('/driver/requests');

    expect(
      await screen.findByText(/KYC approval is required before accepting delivery offers/i)
    ).toBeInTheDocument();
    expect(screen.queryByText(/Online · Ready/i)).not.toBeInTheDocument();
    expect(screen.getAllByText(/^Offline$/i).length).toBeGreaterThan(0);
    expect(screen.getByRole('button', { name: /Accept Job/i })).toBeDisabled();
  });
});
