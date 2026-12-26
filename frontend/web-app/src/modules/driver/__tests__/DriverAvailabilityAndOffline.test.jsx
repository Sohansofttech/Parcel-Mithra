import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DRIVER_AVAILABILITY } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import {
  getDriverSampleStore,
  resetDriverSampleStore,
} from '@/services/driver/driverMockData';

function renderDashboard() {
  return render(
    <MemoryRouter initialEntries={['/driver']}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route index element={<DriverHomePage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('DriverAvailabilityAndOffline integration checks', () => {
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

  it('toggles availability and updates service areas without rendering SAMPLE DATA text', async () => {
    const user = userEvent.setup();
    renderDashboard();

    await user.click(
      await screen.findByRole('button', { name: /Go Offline/i })
    );
    expect(
      screen.queryByText(/SAMPLE DATA/i)
    ).not.toBeInTheDocument();
    expect(
      await screen.findByRole('button', { name: /Go Online/i })
    ).toBeInTheDocument();
    expect(getDriverSampleStore({ DEV: true }).profile.availabilityStatus).toBe(
      DRIVER_AVAILABILITY.OFFLINE
    );

    await user.click(screen.getByRole('button', { name: /Malleswaram/i }));
    await user.click(screen.getByRole('button', { name: /5 km/i }));
    await user.click(
      screen.getByRole('button', { name: /Save Service Areas/i })
    );

    expect(
      await screen.findByText(/Preferred service areas and pickup radius saved/i)
    ).toBeInTheDocument();
    expect(
      getDriverSampleStore({ DEV: true }).profile.serviceAreas
    ).toContain('Malleswaram');
  });

  it('renders offline banner and location-denied banner when offline and geolocation denied', async () => {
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

    renderDashboard();

    expect(await screen.findByText(/You are offline/i)).toBeInTheDocument();
    expect(
      await screen.findByText(/Location permission denied/i)
    ).toBeInTheDocument();
    expect(
      await screen.findByRole('button', { name: /Go Offline/i })
    ).toBeDisabled();
  });
});
