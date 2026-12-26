import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { KYC_STATUS, VEHICLE_CATEGORY_TWO_WHEELER } from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverOnboardingPage } from '@/modules/driver/DriverOnboardingPage';
import { DriverVehiclePage } from '@/modules/driver/DriverVehiclePage';
import * as driverOnboardingService from '@/services/driver/driverOnboardingService';
import * as driverVehicleService from '@/services/driver/driverVehicleService';
import {
  getDriverSampleStore,
  resetDriverSampleStore,
} from '@/services/driver/driverMockData';

function renderOnboardingOrVehicle(initialEntry) {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/driver" element={<DriverLayout />}>
          <Route path="onboarding" element={<DriverOnboardingPage />} />
          <Route path="vehicle" element={<DriverVehiclePage />} />
        </Route>
      </Routes>
    </MemoryRouter>
  );
}

describe('DriverOnboardingAndVehicle integration checks', () => {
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

  it('blocks onboarding submission on invalid inputs and never provides UI KYC approval', async () => {
    const user = userEvent.setup();
    const submitSpy = vi.spyOn(driverOnboardingService, 'submitOnboarding');

    renderOnboardingOrVehicle('/driver/onboarding');
    await screen.findByText(/Driver Onboarding & KYC/i);

    expect(
      screen.queryByRole('button', { name: /approve/i })
    ).not.toBeInTheDocument();

    const phoneInput = screen.getByLabelText(/Phone Number/i);
    await user.clear(phoneInput);
    await user.type(phoneInput, '12345');

    await user.click(
      screen.getByRole('button', { name: /Submit for Verification/i })
    );

    expect(await screen.findByText(/E\.164 format/i)).toBeInTheDocument();
    expect(submitSpy).not.toHaveBeenCalled();
  });

  it('renders retry UI on document upload error and retries cleanly', async () => {
    const user = userEvent.setup();
    const uploadSpy = vi
      .spyOn(driverOnboardingService, 'uploadDocument')
      .mockRejectedValueOnce(new Error('Signed URL expired'))
      .mockResolvedValueOnce({
        isSampleData: true,
        data: {
          type: 'identityProof',
          label: 'Identity Proof',
          status: KYC_STATUS.PENDING,
          fileName: 'aadhaar.pdf',
          mimeType: 'application/pdf',
          sizeBytes: 1024,
          uploadedAt: new Date().toISOString(),
        },
      });

    renderOnboardingOrVehicle('/driver/onboarding');
    await screen.findByText(/Driver Onboarding & KYC/i);

    const fileInput = document.querySelectorAll('input[type="file"]')[0];
    const pdf = new File(['%PDF'], 'aadhaar.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [pdf] } });

    expect(await screen.findByText(/Signed URL expired/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Retry Upload/i }));

    await waitFor(() => {
      expect(screen.queryByText(/Signed URL expired/i)).not.toBeInTheDocument();
    });
    expect(uploadSpy).toHaveBeenCalledTimes(2);
  });

  it('permits only TWO_WHEELER on DriverVehiclePage and validates before saving', async () => {
    const user = userEvent.setup();
    const saveSpy = vi.spyOn(driverVehicleService, 'saveVehicle');

    renderOnboardingOrVehicle('/driver/vehicle');
    await screen.findByText(/My Two-Wheeler Vehicle/i);

    expect(screen.getByText(VEHICLE_CATEGORY_TWO_WHEELER)).toBeInTheDocument();
    expect(screen.queryByText(/MINI_TRUCK/i)).not.toBeInTheDocument();

    const regInput = screen.getByLabelText(/Registration Number/i);
    await user.clear(regInput);
    await user.type(regInput, 'BAD');
    await user.click(screen.getByRole('button', { name: /Save Two-Wheeler/i }));

    expect(
      await screen.findByText(/valid Indian registration plate/i)
    ).toBeInTheDocument();
    expect(saveSpy).not.toHaveBeenCalled();

    await user.clear(regInput);
    await user.type(regInput, 'KA05JK9988');
    await user.click(screen.getByRole('button', { name: /Save Two-Wheeler/i }));

    expect(
      await screen.findByText(/Two-wheeler vehicle details saved/i)
    ).toBeInTheDocument();
    expect(getDriverSampleStore({ DEV: true }).vehicle.registrationNumber).toBe(
      'KA05JK9988'
    );
  });
});
