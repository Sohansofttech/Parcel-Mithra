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
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import { DriverJobDetailPage } from '@/modules/driver/DriverJobDetailPage';
import { OfferCountdownBadge } from '@/modules/driver/components/OfferCountdownBadge';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';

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

  let profileState;
  let offersState;

  beforeEach(() => {
    profileState = {
      id: 'drv-1',
      fullName: 'Karthik Gowda',
      operatingCity: 'Bengaluru',
      kycStatus: KYC_STATUS.APPROVED,
      availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
      serviceAreas: ['Indiranagar'],
      serviceRadiusKm: 5,
      cashJobsBlocked: false,
    };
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
        pickupStop: {
          addressLine: '428, 100 Feet Road, Indiranagar',
          landmark: 'Indiranagar',
          contactName: 'Asha',
          contactPhone: '+919800001111',
        },
        dropStop: {
          addressLine: '80 Feet Road, Koramangala',
          landmark: 'Koramangala',
          contactName: 'Vikram',
          contactPhone: '+919800002222',
        },
        goodsDescription: 'Confidential legal documents',
        specialInstructions: 'Handle upright; collect ₹148 cash at handover',
        estimatedWeightKg: 2.5,
        estimatedDistanceKm: 6.4,
        estimatedDurationMin: 22,
        estimatedFareInr: 148,
        estimatedPayoutInr: 125.8,
        paymentMethod: 'CASH_ON_DELIVERY',
        collectCashInr: 148,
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
    ];

    vi.spyOn(driverProfileService, 'getProfile').mockImplementation(async () => ({
      data: { ...profileState },
      isSampleData: false,
    }));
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
    vi.spyOn(driverJobService, 'getJobDetails').mockImplementation(async (id) => ({
      data: offersState.find((o) => o.id === id),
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
      profileState = { ...profileState, availabilityStatus: DRIVER_AVAILABILITY.ON_TRIP };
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
    profileState.availabilityStatus = DRIVER_AVAILABILITY.OFFLINE;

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

    const declineButtons = screen.getAllByRole('button', { name: /^Decline$/i });
    await user.click(declineButtons[1]);

    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Confirm Decline/i }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    const acceptButton = screen.getByRole('button', { name: /Accept Job/i });
    expect(acceptButton).toBeEnabled();
    await user.click(acceptButton);

    expect(
      await screen.findByText(/Accepted PM-BLR-2026-9012/i)
    ).toBeInTheDocument();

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
