import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  EARNING_ENTRY_TYPE,
  KYC_STATUS,
} from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverEarningsPage } from '@/modules/driver/DriverEarningsPage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as driverJobService from '@/services/driver/driverJobService';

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

  const ledgerAll = [
    {
      id: 'e-1',
      bookingNumber: 'PM-BLR-2026-8790',
      entryType: EARNING_ENTRY_TYPE.TRIP_PAYOUT,
      amountInr: 245,
      currency: 'INR',
      description: 'Trip payout',
      settledAt: null,
      createdAt: new Date().toISOString(),
    },
    {
      id: 'e-2',
      bookingNumber: 'PM-BLR-2026-8790',
      entryType: EARNING_ENTRY_TYPE.PLATFORM_COMMISSION,
      amountInr: -36.75,
      currency: 'INR',
      description: 'Platform commission',
      settledAt: null,
      createdAt: new Date().toISOString(),
    },
    {
      id: 'e-3',
      bookingNumber: null,
      entryType: EARNING_ENTRY_TYPE.WITHDRAWAL,
      amountInr: -250,
      currency: 'INR',
      description: 'Bank payout',
      settledAt: '2026-12-22T10:00:00Z',
      createdAt: '2026-12-22T10:00:00Z',
    },
  ];

  const historyItems = [
    {
      id: 'h-1',
      bookingNumber: 'PM-BLR-2026-8790',
      status: BOOKING_STATUS.COMPLETED,
      vehicleCategory: 'TWO_WHEELER',
      pickupArea: 'Whitefield',
      dropArea: 'Indiranagar',
      finalFareInr: 245,
      driverPayoutInr: 208.25,
      completedAt: '2026-12-28T06:00:00Z',
      pod: {
        recipientName: 'Arjun Kulkarni',
        handoverReference: 'POD-8790-4419',
      },
    },
    {
      id: 'h-2',
      bookingNumber: 'PM-BLR-2026-8711',
      status: BOOKING_STATUS.CANCELLED_BY_DRIVER,
      vehicleCategory: 'TWO_WHEELER',
      pickupArea: 'HSR Layout',
      dropArea: 'BTM Layout',
      finalFareInr: 0,
      driverPayoutInr: 0,
      completedAt: '2026-12-26T12:00:00Z',
      cancellationReason: 'Customer unreachable',
      pod: null,
    },
  ];

  beforeEach(() => {
    vi.spyOn(driverProfileService, 'getProfile').mockResolvedValue({
      data: {
        id: 'drv-1',
        fullName: 'Karthik Gowda',
        operatingCity: 'Bengaluru',
        kycStatus: KYC_STATUS.APPROVED,
        availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
        cashDueInr: 185,
        cashDueLimitInr: 1500,
      },
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: null,
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'getEarningsSummary').mockResolvedValue({
      data: {
        currency: 'INR',
        grossTripPayoutsInr: 245,
        platformCommissionInr: -36.75,
        bonusesAndAdjustmentsInr: 0,
        penaltiesInr: 0,
        withdrawalsInr: -250,
        netEarningsInr: 208.25,
        settledInr: 0,
        pendingSettlementInr: 208.25,
        cashDueInr: 185,
        cashDueLimitInr: 1500,
        cashJobsBlocked: false,
      },
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'listEarningsLedger').mockImplementation(async (params = {}) => ({
      data: params.period === 'today' ? ledgerAll.slice(0, 2) : ledgerAll,
      isSampleData: false,
    }));
    vi.spyOn(driverEarningsService, 'listPayouts').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'getCodOverview').mockResolvedValue({ data: { summary: {}, collections: [], settlements: [] }, isSampleData: false });
    vi.spyOn(driverJobService, 'getTripHistory').mockResolvedValue({
      data: historyItems,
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

  it('renders summary cards, signed INR ledger entries, and switches period filters', async () => {
    const user = userEvent.setup();
    renderEarningsRoute();

    expect(
      await screen.findByText(/Gross Trip Payouts/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/^Platform Commission$/)).toBeInTheDocument();
    expect(screen.getByText(/Net Earnings/i)).toBeInTheDocument();

    expect(screen.getAllByText(/\+₹245\.00/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/-₹36\.75/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/-₹250\.00/i).length).toBeGreaterThan(0);

    await user.click(screen.getByRole('button', { name: /^Today$/i }));
    await waitFor(() => {
      expect(screen.queryByText(/-₹250\.00/i)).not.toBeInTheDocument();
    });

    vi.spyOn(driverEarningsService, 'listEarningsLedger').mockResolvedValueOnce({
      data: [],
      isSampleData: false,
    });
    await user.click(screen.getByRole('button', { name: /^This Week$/i }));
    expect(
      await screen.findByText(/No ledger entries for this period/i)
    ).toBeInTheDocument();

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

    const detailButtons = screen.getAllByRole('button', {
      name: /View POD \/ Details/i,
    });
    await user.click(detailButtons[0]);
    expect(screen.getByText(/Arjun Kulkarni/i)).toBeInTheDocument();
    expect(screen.getByText(/^POD-8790-4419$/i)).toBeInTheDocument();

    await user.selectOptions(
      screen.getByLabelText(/Filter trip status/i),
      'CANCELLED_BY_DRIVER'
    );
    expect(
      screen.queryByText(/PM-BLR-2026-8790/i)
    ).not.toBeInTheDocument();
    expect(screen.getByText(/PM-BLR-2026-8711/i)).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/Filter trip status/i), 'ALL');
    await user.type(
      screen.getByLabelText(/Search trip history/i),
      'Whitefield'
    );
    expect(screen.getByText(/PM-BLR-2026-8790/i)).toBeInTheDocument();
    expect(
      screen.queryByText(/PM-BLR-2026-8711/i)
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
