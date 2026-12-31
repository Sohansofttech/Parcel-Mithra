import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { DriverApplyPage } from '@/modules/driver/DriverApplyPage';
import { DRIVER_ROUTES, ROLES, ROUTES } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import * as driverProfileService from '@/services/driver/driverProfileService';

vi.mock('@/hooks/useAuth', () => ({
  useAuth: vi.fn(),
}));

vi.mock('@/services/driver/driverProfileService', () => ({
  applyAsDriver: vi.fn(),
  getProfile: vi.fn(),
}));

function renderApplyPage(authOverrides = {}) {
  useAuth.mockReturnValue({
    isAuthenticated: true,
    isAuthConfigured: true,
    isCustomerPreview: false,
    user: {
      id: 'user-1',
      fullName: 'Karthik Gowda',
      phone: '+919845012345',
      role: ROLES.CUSTOMER,
      roles: [ROLES.CUSTOMER],
    },
    role: ROLES.CUSTOMER,
    loading: false,
    reloadUser: vi.fn().mockResolvedValue(undefined),
    ...authOverrides,
  });

  return render(
    <MemoryRouter initialEntries={[ROUTES.DRIVER_APPLY]}>
      <Routes>
        <Route path={ROUTES.DRIVER_APPLY} element={<DriverApplyPage />} />
        <Route
          path={DRIVER_ROUTES.onboarding}
          element={<div>Driver Onboarding Destination</div>}
        />
      </Routes>
    </MemoryRouter>
  );
}

describe('DriverApplyPage — Phase 2 Driver Self-Onboarding Entry', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows sign-in and create-account CTAs when unauthenticated', () => {
    renderApplyPage({ isAuthenticated: false, user: null, role: null });

    expect(
      screen.getByText(/Register as a Two-Wheeler Driver Partner/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/Create Account & Apply/i)).toBeInTheDocument();
    expect(screen.getByText(/Sign In to Apply/i)).toBeInTheDocument();
  });

  it('validates two-wheeler confirmation and submits application to onboarding', async () => {
    const reloadUser = vi.fn().mockResolvedValue(undefined);
    driverProfileService.applyAsDriver.mockResolvedValue({
      data: {
        id: 'drv-1',
        kycStatus: 'NOT_SUBMITTED',
        availabilityStatus: 'OFFLINE',
      },
    });

    const user = userEvent.setup();
    renderApplyPage({ reloadUser });

    await user.click(
      screen.getByRole('button', { name: /Continue to KYC Onboarding/i })
    );
    expect(
      screen.getByText(/Confirm you operate an insured two-wheeler/i)
    ).toBeInTheDocument();
    expect(driverProfileService.applyAsDriver).not.toHaveBeenCalled();

    await user.click(screen.getByRole('checkbox'));
    await user.click(
      screen.getByRole('button', { name: /Continue to KYC Onboarding/i })
    );

    await waitFor(() => {
      expect(driverProfileService.applyAsDriver).toHaveBeenCalledWith(
        expect.objectContaining({
          fullName: 'Karthik Gowda',
          phoneE164: '+919845012345',
          operatingCity: 'Bengaluru',
          twoWheelerOnlyAccepted: true,
        })
      );
    });
    expect(reloadUser).toHaveBeenCalled();
    expect(
      await screen.findByText('Driver Onboarding Destination')
    ).toBeInTheDocument();
  });

  it('shows active driver status card when user already has driver_profiles', async () => {
    driverProfileService.getProfile.mockResolvedValue({
      data: {
        id: 'drv-1',
        kycStatus: 'PENDING',
        availabilityStatus: 'OFFLINE',
      },
    });

    renderApplyPage({
      role: ROLES.DRIVER,
      user: {
        id: 'user-1',
        fullName: 'Karthik Gowda',
        roles: [ROLES.CUSTOMER, ROLES.DRIVER],
      },
    });

    expect(
      await screen.findByText(/Your Driver Profile is Already Active/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/PENDING/i)).toBeInTheDocument();
  });
});
