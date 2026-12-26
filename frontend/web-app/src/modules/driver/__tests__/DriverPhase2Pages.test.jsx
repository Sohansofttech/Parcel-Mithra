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
import {
  getDriverSampleStore,
  resetDriverSampleStore,
} from '@/services/driver/driverMockData';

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

  beforeEach(() => {
    resetDriverSampleStore({ DEV: true });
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

    // Toggle Online -> Offline
    const goOfflineBtn = screen.getByRole('button', { name: /Go Offline/i });
    await user.click(goOfflineBtn);
    expect(
      await screen.findByRole('button', { name: /Go Online/i })
    ).toBeInTheDocument();

    // Save service area update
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
    expect(getDriverSampleStore({ DEV: true }).profile.phoneE164).toBe(
      '+919845054321'
    );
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
