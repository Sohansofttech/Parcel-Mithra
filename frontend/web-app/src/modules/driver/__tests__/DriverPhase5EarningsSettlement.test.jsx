import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverEarningsPage } from '@/modules/driver/DriverEarningsPage';
import { DriverProfilePage } from '@/modules/driver/DriverProfilePage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverSupportService from '@/services/driver/driverSupportService';

function renderDriverRoute(initialEntry) {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route path="earnings" element={<DriverEarningsPage />} />
          <Route path="profile" element={<DriverProfilePage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('Driver Phase 5 — Cash-on-Delivery Settlement & Bank Payout Visibility', () => {
  const originalOnLine = Object.getOwnPropertyDescriptor(window.navigator, 'onLine');
  const originalPermissions = Object.getOwnPropertyDescriptor(window.navigator, 'permissions');
  const originalGeolocation = Object.getOwnPropertyDescriptor(window.navigator, 'geolocation');

  beforeEach(() => {
    window.localStorage?.clear();

    vi.spyOn(driverProfileService, 'getProfile').mockResolvedValue({
      data: {
        id: 'drv-1',
        fullName: 'Karthik Gowda',
        phoneE164: '+919845012345',
        operatingCity: 'Bengaluru',
        kycStatus: KYC_STATUS.APPROVED,
        availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
        cashDueInr: 1550,
        cashDueLimitInr: 1500,
        cashJobsBlocked: true,
        bankDetails: {
          accountHolderName: 'Karthik Gowda',
          bankName: 'HDFC Bank',
          accountNumberMasked: 'XXXXXXXX7412',
          ifscCode: 'HDFC0001234',
          upiId: 'karthik@hdfcbank',
          verificationStatus: KYC_STATUS.PENDING,
        },
      },
      isSampleData: false,
    });
    vi.spyOn(driverProfileService, 'getDriverReviews').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getActiveTrip').mockResolvedValue({
      data: null,
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'getTripHistory').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverJobService, 'listJobOffers').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'getEarningsSummary').mockResolvedValue({
      data: {
        currency: 'INR',
        grossTripPayoutsInr: 2000,
        platformCommissionInr: -300,
        bonusesAndAdjustmentsInr: 0,
        penaltiesInr: 0,
        withdrawalsInr: 0,
        netEarningsInr: 1700,
        settledInr: 500,
        pendingSettlementInr: 1200,
        cashDueInr: 1550,
        cashDueLimitInr: 1500,
        cashJobsBlocked: true,
      },
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'listEarningsLedger').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverEarningsService, 'listPayouts').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverSupportService, 'createSupportTicket').mockResolvedValue({
      data: {
        id: 'tkt-99',
        ticketNumber: 'TKT-20261230-0099',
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
      value: { getCurrentPosition: vi.fn(), watchPosition: vi.fn(() => 1), clearWatch: vi.fn() },
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
    if (originalOnLine) Object.defineProperty(window.navigator, 'onLine', originalOnLine);
    if (originalPermissions) Object.defineProperty(window.navigator, 'permissions', originalPermissions);
    if (originalGeolocation) Object.defineProperty(window.navigator, 'geolocation', originalGeolocation);
  });

  it('shows blocked COD settlement card, bank verification strip, and logs settlement request ticket', async () => {
    const user = userEvent.setup();
    renderDriverRoute('/driver/earnings');

    expect(
      await screen.findByText(/COD Orders Paused — Settle Cash Commission Due/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/HDFC Bank · XXXXXXXX7412 \(HDFC0001234\)/i)).toBeInTheDocument();
    expect(screen.getByText(/^PENDING$/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Settle Cash Due/i }));
    await user.type(
      screen.getByLabelText(/UPI \/ Bank Transfer UTR Reference/i),
      'UTR9988776655'
    );
    await user.click(screen.getByRole('button', { name: /Submit Settlement Request/i }));

    await waitFor(() => {
      expect(driverSupportService.createSupportTicket).toHaveBeenCalledWith(
        expect.objectContaining({
          category: 'PAYOUT_OR_CASH',
          description: expect.stringContaining('UTR9988776655'),
        })
      );
    });
    expect(await screen.findByText(/TKT-20261230-0099/i)).toBeInTheDocument();
  });

  it('shows bank verification status hint on DriverProfilePage', async () => {
    renderDriverRoute('/driver/profile');

    expect(
      await screen.findByText(/payout bank account is pending operations verification/i)
    ).toBeInTheDocument();
  });
});
