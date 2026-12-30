import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverProfilePage } from '@/modules/driver/DriverProfilePage';
import { DriverNotificationsPage } from '@/modules/driver/DriverNotificationsPage';
import { AvailabilityControlCard } from '@/modules/driver/components/AvailabilityControlCard';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';

function renderDriverRoute(initialEntry = '/driver') {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route index element={<DriverHomePage />} />
          <Route path="profile" element={<DriverProfilePage />} />
          <Route path="notifications" element={<DriverNotificationsPage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('Driver Portal Phase 2 (Layout, Dashboard, Profile, Alerts)', () => {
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
  let notificationsState;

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
      serviceAreas: ['Indiranagar', 'Koramangala'],
      serviceRadiusKm: 8,
      ratingAvg: 4.86,
      completedTripsCount: 28,
      cashDueInr: 0,
      cashDueLimitInr: 1500,
    };
    notificationsState = [
      {
        id: 'n-1',
        title: 'New Two-Wheeler Delivery Offer nearby',
        body: 'Pickup in Indiranagar',
        channel: 'PUSH',
        isRead: false,
        createdAt: '2026-12-28T05:00:00Z',
      },
      {
        id: 'n-2',
        title: 'Weekly Payout Processed',
        body: 'Settled via NEFT',
        channel: 'IN_APP',
        isRead: false,
        createdAt: '2026-12-27T18:00:00Z',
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
    vi.spyOn(driverProfileService, 'updateServiceAreas').mockImplementation(async (payload) => {
      profileState = {
        ...profileState,
        serviceAreas: [...payload.serviceAreas],
        serviceRadiusKm: payload.serviceRadiusKm,
      };
      return { data: { ...profileState }, isSampleData: false };
    });
    vi.spyOn(driverProfileService, 'updateProfile').mockImplementation(async (payload) => {
      profileState = { ...profileState, ...payload };
      return { data: { ...profileState }, isSampleData: false };
    });
    vi.spyOn(driverProfileService, 'getDriverReviews').mockResolvedValue({
      data: [],
      isSampleData: false,
    });
    vi.spyOn(driverProfileService, 'getNotifications').mockImplementation(async () => ({
      data: notificationsState.map((item) => ({ ...item })),
      isSampleData: false,
    }));
    vi.spyOn(driverProfileService, 'markNotificationRead').mockImplementation(async (id) => {
      notificationsState = notificationsState.map((item) =>
        item.id === id ? { ...item, isRead: true, readAt: '2026-12-28T06:00:00Z' } : item
      );
      return { data: notificationsState.find((i) => i.id === id), isSampleData: false };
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

  it('renders DriverLayout navigation and dashboard controls without sample data banner', async () => {
    const user = userEvent.setup();
    renderDriverRoute('/driver');

    expect(await screen.findByText(/Duty Availability/i)).toBeInTheDocument();
    expect(
      screen.queryByText(/SAMPLE DATA — Development Preview Only/i)
    ).not.toBeInTheDocument();

    expect(
      screen.getByRole('navigation', { name: /Driver desktop navigation/i })
    ).toBeInTheDocument();
    expect(
      screen.getByRole('navigation', { name: /Driver mobile navigation/i })
    ).toBeInTheDocument();
    expect(screen.queryByText(/Switch portal/i)).not.toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /Sign out/i }).length).toBeGreaterThanOrEqual(2);

    const goOfflineBtn = screen.getByRole('button', { name: /Go Offline/i });
    await user.click(goOfflineBtn);
    expect(
      await screen.findByRole('button', { name: /Go Online/i })
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Jayanagar/i }));
    await user.click(screen.getByRole('button', { name: /10 km/i }));
    await user.click(
      screen.getByRole('button', { name: /Save Service Areas/i })
    );
    expect(
      await screen.findByText(/Preferred service areas and pickup radius saved/i)
    ).toBeInTheDocument();
  });

  it('disables Go Online when KYC is not APPROVED and locks ON_TRIP', () => {
    const onToggle = vi.fn();
    const { rerender } = render(
      <MemoryRouter>
        <AvailabilityControlCard
          availabilityStatus={DRIVER_AVAILABILITY.OFFLINE}
          kycStatus={KYC_STATUS.PENDING}
          isOffline={false}
          locationPermission="granted"
          onToggleAvailability={onToggle}
        />
      </MemoryRouter>
    );

    expect(screen.getByRole('button', { name: /Go Online/i })).toBeDisabled();
    expect(
      screen.getByText(/KYC approval by operations\/admin is required/i)
    ).toBeInTheDocument();

    rerender(
      <MemoryRouter>
        <AvailabilityControlCard
          availabilityStatus={DRIVER_AVAILABILITY.ON_TRIP}
          kycStatus={KYC_STATUS.APPROVED}
          isOffline={false}
          locationPermission="granted"
          onToggleAvailability={onToggle}
        />
      </MemoryRouter>
    );

    expect(
      screen.getByRole('link', { name: /View Active Trip/i })
    ).toBeInTheDocument();
  });

  it('shows offline and location-denied banners in DriverLayout', async () => {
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

    renderDriverRoute('/driver');

    expect(await screen.findByText(/You are offline/i)).toBeInTheDocument();
    expect(
      await screen.findByText(/Location permission denied/i)
    ).toBeInTheDocument();
  });

  it('validates and updates DriverProfilePage while keeping server fields read-only', async () => {
    const user = userEvent.setup();
    renderDriverRoute('/driver/profile');

    const phoneInput = await screen.findByLabelText(/Primary Phone/i);
    expect(screen.getByText('4.86 ★')).toBeInTheDocument();

    await user.clear(phoneInput);
    await user.type(phoneInput, '9845012345');
    await user.click(screen.getByRole('button', { name: /Save Profile/i }));

    expect(
      await screen.findByText(/Use Indian E\.164 format/i)
    ).toBeInTheDocument();

    await user.clear(phoneInput);
    await user.type(phoneInput, '+919845054321');
    await user.click(screen.getByRole('button', { name: /Save Profile/i }));

    expect(
      await screen.findByText(/Driver profile details updated/i)
    ).toBeInTheDocument();
    expect(profileState.phoneE164).toBe('+919845054321');
  });

  it('lists driver alerts and marks unread alerts as read', async () => {
    const user = userEvent.setup();
    renderDriverRoute('/driver/notifications');

    expect(
      await screen.findByText(/New Two-Wheeler Delivery Offer nearby/i)
    ).toBeInTheDocument();

    const markButtons = screen.getAllByRole('button', {
      name: /Mark as read/i,
    });
    expect(markButtons).toHaveLength(2);

    await user.click(markButtons[0]);

    await waitFor(() => {
      expect(
        screen.getAllByRole('button', { name: /Mark as read/i })
      ).toHaveLength(1);
    });
  });
});
