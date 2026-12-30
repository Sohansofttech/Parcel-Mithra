import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  DRIVER_AVAILABILITY,
  KYC_STATUS,
  VEHICLE_CATEGORY_TWO_WHEELER,
} from '@/constants/appConstants';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { DriverOnboardingPage } from '@/modules/driver/DriverOnboardingPage';
import { DriverVehiclePage } from '@/modules/driver/DriverVehiclePage';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverOnboardingService from '@/services/driver/driverOnboardingService';
import * as driverVehicleService from '@/services/driver/driverVehicleService';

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

  let vehicleState;

  beforeEach(() => {
    vehicleState = {
      id: 'veh-1',
      category: VEHICLE_CATEGORY_TWO_WHEELER,
      twoWheelerType: 'ELECTRIC_TWO_WHEELER',
      registrationNumber: 'KA03MN4821',
      make: 'Ather',
      model: '450X',
      payloadCapacityKg: 25,
      lengthFt: 1.6,
      widthFt: 1.3,
      heightFt: 1.4,
      insurancePolicyNumber: 'ACKO-994120',
      insuranceExpiryDate: '2028-12-31',
      verificationStatus: KYC_STATUS.PENDING,
    };

    vi.spyOn(driverProfileService, 'getProfile').mockResolvedValue({
      data: {
        id: 'drv-1',
        fullName: 'Karthik Gowda',
        phoneE164: '+919845012345',
        operatingCity: 'Bengaluru',
        kycStatus: KYC_STATUS.NOT_SUBMITTED,
        availabilityStatus: DRIVER_AVAILABILITY.OFFLINE,
        serviceAreas: ['Indiranagar'],
        serviceRadiusKm: 5,
      },
      isSampleData: false,
    });
    vi.spyOn(driverOnboardingService, 'getOnboardingStatus').mockResolvedValue({
      data: {
        kycStatus: KYC_STATUS.NOT_SUBMITTED,
        governmentIdType: 'AADHAAR',
        governmentIdMasked: '',
        licenseNumber: '',
        licenseExpiryDate: '',
        licenseClass: 'MCWG',
        bankAccountHolder: '',
        bankName: '',
        bankAccountMasked: '',
        bankIfscCode: '',
        bankUpiId: '',
        documents: {
          identityProof: { type: 'identityProof', status: KYC_STATUS.NOT_SUBMITTED },
        },
      },
      isSampleData: false,
    });
    vi.spyOn(driverVehicleService, 'getVehicle').mockImplementation(async () => ({
      data: { ...vehicleState },
      isSampleData: false,
    }));
    vi.spyOn(driverVehicleService, 'saveVehicle').mockImplementation(async (payload) => {
      vehicleState = { ...vehicleState, ...payload };
      return { data: { ...vehicleState }, isSampleData: false };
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
        isSampleData: false,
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

    await user.clear(regInput);
    await user.type(regInput, 'KA05JK9988');
    await user.click(screen.getByRole('button', { name: /Save Two-Wheeler/i }));

    expect(
      await screen.findByText(/Two-wheeler vehicle details saved/i)
    ).toBeInTheDocument();
    expect(vehicleState.registrationNumber).toBe('KA05JK9988');
  });
});
