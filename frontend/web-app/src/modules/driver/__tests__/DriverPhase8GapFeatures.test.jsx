import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverProfilePage } from '@/modules/driver/DriverProfilePage';
import { DriverEarningsPage } from '@/modules/driver/DriverEarningsPage';
import { DriverSupportPage } from '@/modules/driver/DriverSupportPage';
import { DriverTrackingNoticeBanner } from '@/modules/driver/components/DriverStateFeedback';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverSupportService from '@/services/driver/driverSupportService';

function renderDriverRoutes(initialEntry) {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route index element={<DriverHomePage />} />
          <Route path="profile" element={<DriverProfilePage />} />
          <Route path="earnings" element={<DriverEarningsPage />} />
          <Route path="support" element={<DriverSupportPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('Driver Portal Guide Enhancements (Bank, Tracking Notice, COD/Payouts, Support)', () => {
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
  let ticketsState;

  beforeEach(() => {
    profileState = {
      id: 'drv-1',
      fullName: 'Karthik Gowda',
      email: 'karthik@example.com',
      phoneE164: '+919845012345',
      emergencyContact: '+919845099887',
      operatingCity: 'Bengaluru',
      preferredLanguage: 'English / Kannada',
      kycStatus: KYC_STATUS.APPROVED,
      availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
      serviceAreas: ['Indiranagar'],
      serviceRadiusKm: 5,
      ratingAvg: 4.9,
      completedTripsCount: 20,
      cashDueInr: 185,
      cashDueLimitInr: 1500,
      cashJobsBlocked: false,
      bankDetails: {
        accountHolderName: 'Karthik Gowda',
        bankName: 'HDFC Bank',
        accountNumberMasked: 'XXXXXXXX7412',
        ifscCode: 'HDFC0001234',
        upiId: 'karthik@hdfcbank',
        verificationStatus: KYC_STATUS.PENDING,
      },
    };
    ticketsState = [];

    vi.spyOn(driverProfileService, 'getProfile').mockImplementation(async () => ({
      data: { ...profileState },
      isSampleData: false,
    }));
    vi.spyOn(driverProfileService, 'updateBankDetails').mockImplementation(async (payload) => {
      profileState = {
        ...profileState,
        bankDetails: { ...payload, verificationStatus: KYC_STATUS.PENDING },
      };
      return { data: { ...profileState }, isSampleData: false };
    });
    vi.spyOn(driverProfileService, 'getDriverReviews').mockResolvedValue({
      data: [
        {
          id: 'rev-1',
          bookingNumber: 'PM-BLR-2026-8700',
          rating: 5,
          comment: 'Reached Whitefield pickup quickly',
          createdAt: '2026-12-27T10:00:00Z',
        },
      ],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'getEarningsSummary').mockResolvedValue({
      data: {
        currency: 'INR',
        grossTripPayoutsInr: 1200,
        platformCommissionInr: -180,
        bonusesAndAdjustmentsInr: 0,
        penaltiesInr: 0,
        withdrawalsInr: -500,
        netEarningsInr: 1020,
        settledInr: 500,
        pendingSettlementInr: 520,
        cashDueInr: 185,
        cashDueLimitInr: 1500,
        cashJobsBlocked: false,
      },
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'listEarningsLedger').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'listPayouts').mockResolvedValue({
      data: [
        {
          id: 'pay-1',
          referenceNumber: 'UTR-HDFC-20261222-881',
          amountInr: 500,
          currency: 'INR',
          bankAccountMasked: 'XXXXXXXX7412',
          ifscCode: 'HDFC0001234',
          status: 'SETTLED',
          initiatedAt: '2026-12-22T09:00:00Z',
          settledAt: '2026-12-22T12:00:00Z',
        },
      ],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'getCodOverview').mockResolvedValue({ data: { summary: {}, collections: [], settlements: [] }, isSampleData: false });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: null,
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getTripHistory').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverSupportService, 'listSupportTickets').mockImplementation(async () => ({
      data: [...ticketsState],
      isSampleData: false,
    }));
    vi.spyOn(driverSupportService, 'createSupportTicket').mockImplementation(async (payload) => {
      const created = {
        id: 'tkt-uuid-1',
        ticketNumber: 'TKT-20261228-0001',
        category: payload.category,
        bookingNumber: payload.bookingNumber,
        subject: payload.subject,
        description: payload.description,
        status: 'OPEN',
        resolutionNote: null,
        createdAt: new Date().toISOString(),
      };
      ticketsState.unshift(created);
      return { data: created, isSampleData: false };
    });

    Object.defineProperty(window.navigator, 'onLine', {
      configurable: true,
      value: true,
    });
    Object.defineProperty(window.navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: vi.fn((cb) =>
          cb({ coords: { latitude: 12.9716, longitude: 77.5946 } })
        ),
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

  it('displays visible Tracking is on notice and reconnect state when offline', async () => {
    renderDriverRoutes('/driver');

    expect(await screen.findByText(/Tracking is on/i)).toBeInTheDocument();

    const { rerender } = render(
      <DriverTrackingNoticeBanner
        isTracking
        isOffline={false}
        lastLocationAt="2026-12-28T05:30:00Z"
      />
    );
    expect(screen.getByText(/Last GPS sync:/i)).toBeInTheDocument();

    rerender(
      <DriverTrackingNoticeBanner
        isTracking
        isOffline
        lastLocationAt="2026-12-28T05:30:00Z"
      />
    );
    expect(screen.getByText(/Tracking paused \(offline\)/i)).toBeInTheDocument();
    expect(screen.getByText(/Reconnecting/i)).toBeInTheDocument();
  });

  it('validates and updates bank payout details and renders customer ratings on DriverProfilePage', async () => {
    const user = userEvent.setup();
    renderDriverRoutes('/driver/profile');

    expect(
      await screen.findByText(/Bank & Weekly Payout Details/i)
    ).toBeInTheDocument();
    expect(
      await screen.findByText(/Reached Whitefield pickup quickly/i)
    ).toBeInTheDocument();

    const ifscInput = screen.getByLabelText(/IFSC Code/i);
    await user.clear(ifscInput);
    await user.type(ifscInput, 'INVALID');
    await user.click(screen.getByRole('button', { name: /Save Bank Details/i }));

    expect(
      await screen.findByText(/valid 11-character IFSC code/i)
    ).toBeInTheDocument();

    await user.clear(ifscInput);
    await user.type(ifscInput, 'ICIC0001234');
    await user.click(screen.getByRole('button', { name: /Save Bank Details/i }));

    expect(
      await screen.findByText(/Bank payout details updated/i)
    ).toBeInTheDocument();
  });

  it('renders Cash Commission Due card and Bank Payouts tab on DriverEarningsPage', async () => {
    const user = userEvent.setup();
    renderDriverRoutes('/driver/earnings');

    expect(
      await screen.findByText(/Cash Commission Due/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/₹185\.00/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Bank Payouts/i }));
    expect(
      await screen.findByText(/UTR-HDFC-20261222-881/i)
    ).toBeInTheDocument();
  });

  it('submits and lists support tickets with ticketNumber on DriverSupportPage', async () => {
    const user = userEvent.setup();
    renderDriverRoutes('/driver/support?booking=PM-BLR-2026-9012');

    expect(
      await screen.findByText(/Driver Support & Issue Reporting/i)
    ).toBeInTheDocument();
    expect(
      screen.getByLabelText(/Booking Number/i)
    ).toHaveValue('PM-BLR-2026-9012');

    await user.type(
      screen.getByLabelText(/Subject/i),
      'Receiver phone switched off at drop'
    );
    await user.type(
      screen.getByLabelText(/Details/i),
      'Waited 15 minutes at Koramangala gate; requesting parcel return approval.'
    );
    await user.click(
      screen.getByRole('button', { name: /Submit Support Ticket/i })
    );

    await waitFor(() => {
      expect(
        screen.getByText(/Receiver phone switched off at drop/i)
      ).toBeInTheDocument();
      expect(screen.getByText(/^TKT-20261228-0001$/i)).toBeInTheDocument();
    });
  });
});
