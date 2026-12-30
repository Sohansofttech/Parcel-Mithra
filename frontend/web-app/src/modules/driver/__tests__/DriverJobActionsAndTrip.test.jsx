import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  KYC_STATUS,
} from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import { DriverActiveTripPage } from '@/modules/driver/DriverActiveTripPage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';

function renderDriverJobRoutes(initialEntry) {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route path="requests" element={<DriverRequestsPage />} />
          <Route path="active" element={<DriverActiveTripPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('DriverJobActionsAndTrip integration checks', () => {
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

  let offersState;

  beforeEach(() => {
    offersState = [
      {
        id: 'offer-blr-901',
        bookingId: 'bkg-901',
        bookingNumber: 'PM-BLR-2026-9012',
        status: BOOKING_STATUS.SEARCHING_DRIVER,
        offerStatus: 'AVAILABLE',
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        pickupArea: 'Indiranagar',
        dropArea: 'Koramangala',
        goodsDescription: 'Sealed parcel',
        estimatedWeightKg: 2.5,
        estimatedDistanceKm: 6.4,
        estimatedDurationMin: 22,
        estimatedFareInr: 148,
        estimatedPayoutInr: 125.8,
        paymentMethod: 'RAZORPAY_UPI',
        currency: 'INR',
        expiresAt: new Date(Date.now() + 600000).toISOString(),
      },
      {
        id: 'offer-blr-902',
        bookingId: 'bkg-902',
        bookingNumber: 'PM-BLR-2026-9015',
        status: BOOKING_STATUS.SEARCHING_DRIVER,
        offerStatus: 'AVAILABLE',
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        pickupArea: 'HSR Layout',
        dropArea: 'BTM Layout',
        goodsDescription: 'Bakery box',
        estimatedWeightKg: 4.0,
        estimatedDistanceKm: 4.5,
        estimatedDurationMin: 18,
        estimatedFareInr: 120,
        estimatedPayoutInr: 102,
        paymentMethod: 'RAZORPAY_UPI',
        currency: 'INR',
        expiresAt: new Date(Date.now() + 600000).toISOString(),
      },
      {
        id: 'offer-blr-899',
        bookingId: 'bkg-899',
        bookingNumber: 'PM-BLR-2026-8999',
        status: BOOKING_STATUS.EXPIRED,
        offerStatus: 'EXPIRED',
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        pickupArea: 'Whitefield',
        dropArea: 'Marathahalli',
        goodsDescription: 'Books',
        estimatedWeightKg: 1.5,
        estimatedDistanceKm: 5.0,
        estimatedDurationMin: 20,
        estimatedFareInr: 110,
        estimatedPayoutInr: 93.5,
        paymentMethod: 'RAZORPAY_UPI',
        currency: 'INR',
        expiresAt: '2026-12-01T10:00:00Z',
      },
    ];

    vi.spyOn(driverProfileService, 'getProfile').mockResolvedValue({
      data: {
        id: 'drv-1',
        fullName: 'Karthik Gowda',
        operatingCity: 'Bengaluru',
        kycStatus: KYC_STATUS.APPROVED,
        availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
      },
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: null,
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'listJobOffers').mockImplementation(async (params = {}) => ({
      data: params.status
        ? offersState.filter((o) => o.offerStatus === params.status)
        : [...offersState],
      isSampleData: false,
    }));
    vi.spyOn(driverJobService, 'declineJob').mockImplementation(async (id, reason) => {
      offersState = offersState.map((o) =>
        o.id === id ? { ...o, offerStatus: 'DECLINED', declineReason: reason } : o
      );
      return { data: offersState.find((o) => o.id === id), isSampleData: false };
    });
    vi.spyOn(driverJobService, 'acceptJob').mockImplementation(async (id) => {
      offersState = offersState.map((o) =>
        o.id === id ? { ...o, offerStatus: 'ACCEPTED', status: BOOKING_STATUS.DRIVER_ASSIGNED } : o
      );
      return { data: { id: 'bkg-901', bookingNumber: 'PM-BLR-2026-9012' }, isSampleData: false };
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

  it('disables Accept/Decline on expired offers and handles Accept and Decline', async () => {
    const user = userEvent.setup();
    renderDriverJobRoutes('/driver/requests');

    expect(await screen.findByText(/PM-BLR-2026-9012/i)).toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: /Expired \/ Declined/i })
    );
    expect(screen.getByText(/PM-BLR-2026-8999/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Accept Job/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /^Decline$/i })).toBeDisabled();

    await user.click(
      screen.getByRole('button', { name: /Available Offers/i })
    );
    const declineButtons = screen.getAllByRole('button', {
      name: /^Decline$/i,
    });
    await user.click(declineButtons[1]);
    await user.click(
      await screen.findByRole('button', { name: /Confirm Decline/i })
    );

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Accept Job/i }));
    expect(
      await screen.findByText(/Accepted PM-BLR-2026-9012/i)
    ).toBeInTheDocument();
  });

  it('shows only allowedTransitions on active trip and enforces POD on IN_TRANSIT -> DELIVERED', async () => {
    const user = userEvent.setup();

    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValueOnce({
      isSampleData: false,
      data: {
        id: 'trip-strict-1',
        bookingNumber: 'PM-BLR-2026-7777',
        status: BOOKING_STATUS.LOADING,
        allowedTransitions: [BOOKING_STATUS.IN_TRANSIT],
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        goodsDescription: 'Electronics parcel',
        estimatedWeightKg: 3.5,
        estimatedDistanceKm: 4.2,
        driverPayoutInr: 95,
        stageTimestamps: {},
        stops: [
          {
            id: 's1',
            stopType: 'PICKUP',
            addressLine: 'Indiranagar',
            contactName: 'Amit',
            contactPhone: '+9198XXXXXX01',
          },
          {
            id: 's2',
            stopType: 'DROP',
            addressLine: 'Koramangala',
            contactName: 'Sneha',
            contactPhone: '+9198XXXXXX02',
          },
        ],
      },
    });

    renderDriverJobRoutes('/driver/active');

    expect(
      await screen.findByRole('button', { name: /Start Transit to Drop/i })
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /Cancel Trip/i })
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /Mark Arrived/i })
    ).not.toBeInTheDocument();

    vi.spyOn(driverJobService, 'transitionTripStatus').mockResolvedValueOnce({
      isSampleData: false,
      data: {
        id: 'trip-strict-1',
        bookingNumber: 'PM-BLR-2026-7777',
        status: BOOKING_STATUS.IN_TRANSIT,
        allowedTransitions: [BOOKING_STATUS.COMPLETED],
        vehicleCategory: 'TWO_WHEELER',
        city: 'Bengaluru',
        goodsDescription: 'Electronics parcel',
        estimatedWeightKg: 3.5,
        estimatedDistanceKm: 4.2,
        driverPayoutInr: 95,
        stageTimestamps: {},
        stops: [
          { id: 's1', stopType: 'PICKUP', addressLine: 'Indiranagar' },
          {
            id: 's2',
            stopType: 'DROP',
            addressLine: 'Koramangala',
            contactName: 'Sneha',
          },
        ],
      },
    });

    await user.click(
      screen.getByRole('button', { name: /Start Transit to Drop/i })
    );

    expect(
      await screen.findByText(/Proof of Delivery \(POD\)/i)
    ).toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: /Submit POD & Mark Delivered/i })
    );
    expect(
      await screen.findByText(/Enter a handover reference or delivery OTP/i)
    ).toBeInTheDocument();
  });
});
