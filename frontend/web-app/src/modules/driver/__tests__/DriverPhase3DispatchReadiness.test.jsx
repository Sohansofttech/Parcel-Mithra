import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  KYC_STATUS,
} from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as offerAlertSound from '@/modules/driver/utils/offerAlertSound';

function renderDriverRoutes(initialEntry = '/driver') {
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

describe('Driver Phase 3 — Real-Time Job Offers, Alerts & GPS Revocation Recovery', () => {
  const originalOnLine = Object.getOwnPropertyDescriptor(window.navigator, 'onLine');
  const originalPermissions = Object.getOwnPropertyDescriptor(window.navigator, 'permissions');
  const originalGeolocation = Object.getOwnPropertyDescriptor(window.navigator, 'geolocation');

  let profileState;
  let offersState;

  beforeEach(() => {
    window.localStorage?.clear();
    profileState = {
      id: 'drv-1',
      fullName: 'Karthik Gowda',
      operatingCity: 'Bengaluru',
      kycStatus: KYC_STATUS.APPROVED,
      availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
      serviceAreas: ['Indiranagar'],
      serviceRadiusKm: 5,
      ratingAvg: 4.9,
      completedTripsCount: 10,
    };

    offersState = [
      {
        id: 'offer-101',
        bookingId: 'bkg-101',
        bookingNumber: 'PM-BLR-101',
        status: BOOKING_STATUS.SEARCHING_DRIVER,
        offerStatus: 'AVAILABLE',
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        pickupArea: 'Indiranagar',
        dropArea: 'Koramangala',
        goodsDescription: 'Parcel',
        estimatedWeightKg: 2,
        estimatedDistanceKm: 4.2,
        estimatedDurationMin: 15,
        estimatedFareInr: 95,
        estimatedPayoutInr: 80.75,
        paymentMethod: 'RAZORPAY_UPI',
        currency: 'INR',
        expiresAt: new Date(Date.now() + 300000).toISOString(),
      },
    ];

    vi.spyOn(driverProfileService, 'getProfile').mockImplementation(async () => ({
      data: { ...profileState },
      isSampleData: false,
    }));
    vi.spyOn(driverProfileService, 'updateAvailability').mockImplementation(async (status) => {
      profileState = { ...profileState, availabilityStatus: status };
      return { data: { ...profileState }, isSampleData: false };
    });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: null,
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getTripHistory').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'getEarningsSummary').mockResolvedValue({
      data: { netEarningsInr: 0 },
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'listJobOffers').mockImplementation(async () => ({
      data: [...offersState],
      isSampleData: false,
    }));
    vi.spyOn(offerAlertSound, 'playNewOfferChime').mockImplementation(() => {});

    Object.defineProperty(window.navigator, 'onLine', {
      configurable: true,
      value: true,
    });
    Object.defineProperty(window.navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: vi.fn(),
        watchPosition: vi.fn(() => 1),
        clearWatch: vi.fn(),
      },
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
    if (originalOnLine) Object.defineProperty(window.navigator, 'onLine', originalOnLine);
    if (originalPermissions) Object.defineProperty(window.navigator, 'permissions', originalPermissions);
    if (originalGeolocation) Object.defineProperty(window.navigator, 'geolocation', originalGeolocation);
  });

  it('shows live offer badge, top alert banner on dashboard, and toggles alert sound', async () => {
    const user = userEvent.setup();
    renderDriverRoutes('/driver');

    expect(
      await screen.findByLabelText(/1 available job offers/i)
    ).toBeInTheDocument();
    expect(
      screen.getByText(/1 delivery offer available/i)
    ).toBeInTheDocument();

    const muteBtn = screen.getByRole('button', { name: /Mute offer alert sound/i });
    await user.click(muteBtn);
    expect(
      screen.getByRole('button', { name: /Enable offer alert sound/i })
    ).toBeInTheDocument();
  });

  it('polls for newly arrived offers, plays alert chime, and recovers when accept races', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    renderDriverRoutes('/driver/requests');

    expect(await screen.findByText(/PM-BLR-101/i)).toBeInTheDocument();
    expect(screen.getByText(/Live offer feed active/i)).toBeInTheDocument();

    offersState = [
      ...offersState,
      {
        ...offersState[0],
        id: 'offer-102',
        bookingId: 'bkg-102',
        bookingNumber: 'PM-BLR-102',
      },
    ];

    await act(async () => {
      vi.advanceTimersByTime(10000);
    });

    expect(await screen.findByText(/PM-BLR-102/i)).toBeInTheDocument();
    await waitFor(() => {
      expect(offerAlertSound.playNewOfferChime).toHaveBeenCalled();
    });

    vi.spyOn(driverJobService, 'acceptJob').mockRejectedValueOnce(
      new Error('Booking has already been assigned')
    );
    offersState = offersState.filter((o) => o.id !== 'offer-101');

    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    const acceptButtons = screen.getAllByRole('button', { name: /Accept Job/i });
    await user.click(acceptButtons[0]);

    expect(
      await screen.findByText(/Booking has already been assigned/i)
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByText(/PM-BLR-101/i)).not.toBeInTheDocument();
    });
  });

  it('provides Switch Offline recovery when location permission is denied while ONLINE', async () => {
    Object.defineProperty(window.navigator, 'permissions', {
      configurable: true,
      value: {
        query: vi.fn().mockResolvedValue({ state: 'denied', onchange: null }),
      },
    });

    const user = userEvent.setup();
    renderDriverRoutes('/driver');

    expect(
      await screen.findByText(/Location permission denied while ONLINE/i)
    ).toBeInTheDocument();

    const switchOfflineBtn = screen.getByRole('button', { name: /Switch Offline/i });
    await user.click(switchOfflineBtn);

    await waitFor(() => {
      expect(driverProfileService.updateAvailability).toHaveBeenCalledWith(
        DRIVER_AVAILABILITY.OFFLINE
      );
    });
  });
});
