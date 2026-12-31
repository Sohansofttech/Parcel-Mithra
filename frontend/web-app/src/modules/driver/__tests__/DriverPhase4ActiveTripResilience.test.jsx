import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { BOOKING_STATUS, DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverActiveTripPage } from '@/modules/driver/DriverActiveTripPage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverTrackingService from '@/services/driver/driverTrackingService';

vi.mock('@/services/integrations/integrationsConfig', () => ({
  integrationsConfig: {
    googleMapsApiKey: 'test-maps-browser-key',
    isGoogleMapsConfigured: true,
  },
}));

function renderActiveTrip() {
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

describe('Driver Phase 4 — Two-Wheeler Navigation & GPS Telemetry Resilience', () => {
  const originalOnLine = Object.getOwnPropertyDescriptor(window.navigator, 'onLine');
  const originalPermissions = Object.getOwnPropertyDescriptor(window.navigator, 'permissions');
  const originalGeolocation = Object.getOwnPropertyDescriptor(window.navigator, 'geolocation');

  let watchCallback;

  beforeEach(() => {
    window.localStorage?.clear();
    watchCallback = null;

    vi.spyOn(driverProfileService, 'getProfile').mockResolvedValue({
      data: {
        id: 'drv-1',
        fullName: 'Karthik Gowda',
        operatingCity: 'Bengaluru',
        kycStatus: KYC_STATUS.APPROVED,
        availabilityStatus: DRIVER_AVAILABILITY.ON_TRIP,
      },
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'listJobOffers').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: {
        id: 'trip-901',
        bookingNumber: 'PM-BLR-901',
        status: BOOKING_STATUS.DRIVER_ASSIGNED,
        allowedTransitions: ['HEADING_TO_PICKUP', BOOKING_STATUS.DRIVER_ARRIVED_PICKUP],
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        goodsDescription: 'Electronics box',
        estimatedWeightKg: 4,
        estimatedDistanceKm: 5.2,
        estimatedFareInr: 120,
        driverPayoutInr: 102,
        paymentMethod: 'RAZORPAY_UPI',
        collectCashInr: 0,
        stageTimestamps: {},
        stops: [
          {
            id: 'stop-1',
            stopType: 'PICKUP',
            addressLine: '100ft Rd, Indiranagar',
            latitude: 12.9784,
            longitude: 77.6408,
            contactName: 'Asha',
          },
          {
            id: 'stop-2',
            stopType: 'DROP',
            addressLine: '80ft Rd, Koramangala',
            latitude: 12.9352,
            longitude: 77.6245,
            contactName: 'Vikram',
          },
        ],
      },
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'transitionTripStatus').mockResolvedValue({
      data: {
        id: 'trip-901',
        bookingNumber: 'PM-BLR-901',
        status: 'HEADING_TO_PICKUP',
        allowedTransitions: [BOOKING_STATUS.DRIVER_ARRIVED_PICKUP],
        stops: [],
      },
      isSampleData: false,
    });

    Object.defineProperty(window.navigator, 'onLine', { configurable: true, value: true });
    Object.defineProperty(window.navigator, 'permissions', {
      configurable: true,
      value: { query: vi.fn().mockResolvedValue({ state: 'granted', onchange: null }) },
    });
    Object.defineProperty(window.navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: vi.fn(),
        watchPosition: vi.fn((cb) => {
          watchCallback = cb;
          return 1;
        }),
        clearWatch: vi.fn(),
      },
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
    if (originalOnLine) Object.defineProperty(window.navigator, 'onLine', originalOnLine);
    if (originalPermissions) Object.defineProperty(window.navigator, 'permissions', originalPermissions);
    if (originalGeolocation) Object.defineProperty(window.navigator, 'geolocation', originalGeolocation);
  });

  it('builds two-wheeler Google Maps direction links and toggles optional route preview', async () => {
    const user = userEvent.setup();
    renderActiveTrip();

    const mapsLinks = await screen.findAllByRole('link', { name: /Open in Google Maps/i });
    expect(mapsLinks[0]).toHaveAttribute(
      'href',
      expect.stringContaining('travelmode=two-wheeler')
    );
    expect(mapsLinks[0]).toHaveAttribute(
      'href',
      expect.stringContaining('12.9784%2C77.6408')
    );

    const fullRouteLink = screen.getByRole('link', {
      name: /Two-Wheeler Route \(Pickup → Drop\)/i,
    });
    expect(fullRouteLink).toHaveAttribute(
      'href',
      expect.stringContaining('travelmode=two-wheeler')
    );

    await user.click(screen.getByRole('button', { name: /Show Map Preview/i }));
    expect(screen.getByTitle(/Two-wheeler route map preview/i)).toBeInTheDocument();
  });

  it('shows Retry GPS Sync on telemetry failure, recovers on retry, and attaches coordinates to stage transitions', async () => {
    vi.spyOn(driverTrackingService, 'reportDriverLocation')
      .mockRejectedValueOnce(new Error('Gateway timeout'))
      .mockResolvedValueOnce({
        data: { id: 'loc-1', bookingId: 'trip-901', recordedAt: '2026-12-30T07:00:00Z' },
        isSampleData: false,
      });

    const user = userEvent.setup();
    renderActiveTrip();

    await screen.findByText(/Active Two-Wheeler Trip/i);
    await waitFor(() => expect(typeof watchCallback).toBe('function'));

    await act(async () => {
      watchCallback({
        coords: { latitude: 12.9716, longitude: 77.5946, heading: 90, speed: 5, accuracy: 12 },
      });
    });

    expect(await screen.findByText(/Sync failed/i)).toBeInTheDocument();
    const retryButtons = screen.getAllByRole('button', { name: /Retry GPS Sync/i });
    await user.click(retryButtons[0]);

    expect(await screen.findByText(/Synced ·/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Start Heading to Pickup/i }));
    expect(driverJobService.transitionTripStatus).toHaveBeenCalledWith(
      'trip-901',
      'HEADING_TO_PICKUP',
      expect.objectContaining({
        latitude: 12.9716,
        longitude: 77.5946,
      })
    );
  });
});
