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
import { DocumentUploadCard } from '@/modules/driver/components/DocumentUploadCard';
import {
  getDocumentFileError,
  validateDrivingLicenseNumber,
  validateFutureDate,
  validateGovernmentId,
  validateIndianPhone,
  validateTwoWheelerPayloadKg,
  validateVehicleRegistration,
} from '@/modules/driver/utils/driverValidators';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverOnboardingService from '@/services/driver/driverOnboardingService';
import * as driverVehicleService from '@/services/driver/driverVehicleService';

function renderDriverSubRoute(initialEntry) {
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

describe('Driver Phase 3 — Validators, Onboarding, Document Upload & Two-Wheeler Vehicle', () => {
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

  let onboardingState;
  let vehicleState;

  beforeEach(() => {
    onboardingState = {
      kycStatus: KYC_STATUS.NOT_SUBMITTED,
      governmentIdType: 'AADHAAR',
      governmentIdMasked: 'XXXX-XXXX-4912',
      licenseNumber: 'KA0320210045812',
      licenseExpiryDate: '2030-12-31',
      licenseClass: 'MCWG',
      bankAccountHolder: 'Karthik Gowda',
      bankName: 'HDFC Bank',
      bankAccountMasked: 'XXXXXXXX7412',
      bankIfscCode: 'HDFC0001234',
      bankUpiId: 'karthik@hdfcbank',
      documents: {
        identityProof: { type: 'identityProof', status: KYC_STATUS.NOT_SUBMITTED },
      },
    };
    vehicleState = {
      id: 'veh-1',
      category: VEHICLE_CATEGORY_TWO_WHEELER,
      twoWheelerType: 'SCOOTER',
      registrationNumber: 'KA01AB1234',
      make: 'Honda',
      model: 'Activa 6G',
      payloadCapacityKg: 25,
      lengthFt: 1.5,
      widthFt: 1.2,
      heightFt: 1.3,
      insurancePolicyNumber: 'ACKO-12345',
      insuranceExpiryDate: '2029-12-31',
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
    vi.spyOn(driverOnboardingService, 'getOnboardingStatus').mockImplementation(async () => ({
      data: { ...onboardingState },
      isSampleData: false,
    }));
    vi.spyOn(driverOnboardingService, 'submitOnboarding').mockImplementation(async (payload) => {
      onboardingState = {
        ...onboardingState,
        ...payload,
        kycStatus: KYC_STATUS.PENDING,
      };
      return { data: { ...onboardingState }, isSampleData: false };
    });
    vi.spyOn(driverVehicleService, 'getVehicle').mockImplementation(async () => ({
      data: { ...vehicleState },
      isSampleData: false,
    }));
    vi.spyOn(driverVehicleService, 'saveVehicle').mockImplementation(async (payload) => {
      vehicleState = {
        ...vehicleState,
        ...payload,
        category: VEHICLE_CATEGORY_TWO_WHEELER,
        payloadCapacityKg: Number(payload.payloadCapacityKg),
      };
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

  it('validates phone, IDs, DL, plate, payload limits, expiry dates, and files', () => {
    expect(validateIndianPhone('+919845012345')).toBeNull();
    expect(validateIndianPhone('9845012345')).toMatch(/E\.164/i);

    expect(validateGovernmentId('AADHAAR', 'XXXX-XXXX-4912')).toBeNull();
    expect(validateGovernmentId('PAN', 'ABCDE1234F')).toBeNull();
    expect(validateGovernmentId('PAN', '12345')).toMatch(/valid 10-character PAN/i);

    expect(validateDrivingLicenseNumber('KA0320210045812')).toBeNull();
    expect(validateVehicleRegistration('KA01AB1234')).toBeNull();
    expect(validateVehicleRegistration('INVALID')).toMatch(/valid Indian registration/i);

    expect(validateTwoWheelerPayloadKg(25)).toBeNull();
    expect(validateTwoWheelerPayloadKg(80)).toMatch(/between 1 and 50 kg/i);

    expect(
      validateFutureDate('2020-01-01', 'Insurance expiry date', new Date('2026-12-24'))
    ).toMatch(/future date/i);

    const badFile = new File(['abc'], 'doc.txt', { type: 'text/plain' });
    expect(getDocumentFileError(badFile)).toMatch(/JPEG, PNG, or PDF/i);

    const bigFile = new File([new Uint8Array(6 * 1024 * 1024)], 'big.pdf', {
      type: 'application/pdf',
    });
    expect(getDocumentFileError(bigFile)).toMatch(/5 MB/i);
  });

  it('renders DocumentUploadCard with retry on failure and never renders Approve KYC', async () => {
    const user = userEvent.setup();
    const onSelectFile = vi.fn();
    const onRetry = vi.fn();

    render(
      <DocumentUploadCard
        documentType="identityProof"
        title="Identity Proof"
        required
        status={KYC_STATUS.REJECTED}
        rejectionReason="Blurred Aadhaar photo"
        uploadError="Upload timed out"
        onSelectFile={onSelectFile}
        onRetry={onRetry}
      />
    );

    expect(screen.getByText(/Blurred Aadhaar photo/i)).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /approve kyc/i })
    ).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Retry Upload/i }));
    expect(onRetry).not.toHaveBeenCalled();

    const fileInput = document.querySelector('input[type="file"]');
    const validFile = new File(['%PDF'], 'id.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [validFile] } });
    expect(onSelectFile).toHaveBeenCalledWith('identityProof', validFile);

    await user.click(screen.getByRole('button', { name: /Retry Upload/i }));
    expect(onRetry).toHaveBeenCalledWith('identityProof', validFile);
  });

  it('handles onboarding submission to PENDING without frontend KYC approval', async () => {
    const user = userEvent.setup();
    renderDriverSubRoute('/driver/onboarding');

    expect(
      await screen.findByText(/Driver Onboarding & KYC/i)
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /approve kyc/i })
    ).not.toBeInTheDocument();

    await user.click(
      screen.getByRole('button', { name: /Submit for Verification/i })
    );
    expect(
      await screen.findByText(/Confirm the compliance declaration/i)
    ).toBeInTheDocument();

    await user.click(
      screen.getByRole('checkbox', { name: /driving licence, two-wheeler RC/i })
    );
    await user.click(
      screen.getByRole('button', { name: /Submit for Verification/i })
    );

    expect(
      await screen.findByText(/KYC status is now PENDING review/i)
    ).toBeInTheDocument();
    expect(onboardingState.kycStatus).toBe(KYC_STATUS.PENDING);
  });

  it('shows upload error retry UI when document upload service fails', async () => {
    const spy = vi
      .spyOn(driverOnboardingService, 'uploadDocument')
      .mockRejectedValueOnce(new Error('Storage upload failed'));

    renderDriverSubRoute('/driver/onboarding');
    await screen.findByText(/Driver Onboarding & KYC/i);

    const fileInputs = document.querySelectorAll('input[type="file"]');
    const validPdf = new File(['%PDF'], 'id-front.pdf', {
      type: 'application/pdf',
    });
    fireEvent.change(fileInputs[0], { target: { files: [validPdf] } });

    expect(await screen.findByText(/Storage upload failed/i)).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: /Retry Upload/i })
    ).toBeInTheDocument();
    expect(spy).toHaveBeenCalledTimes(1);
  });

  it('locks DriverVehiclePage to TWO_WHEELER and validates payload capacity', async () => {
    const user = userEvent.setup();
    renderDriverSubRoute('/driver/vehicle');

    expect(
      await screen.findByText(/My Two-Wheeler Vehicle/i)
    ).toBeInTheDocument();
    expect(screen.getByText(VEHICLE_CATEGORY_TWO_WHEELER)).toBeInTheDocument();
    expect(screen.queryByText(/MINI_TRUCK/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/THREE_WHEELER/i)).not.toBeInTheDocument();

    const payloadInput = screen.getByLabelText(/Payload Capacity/i);
    await user.clear(payloadInput);
    await user.type(payloadInput, '120');
    await user.click(screen.getByRole('button', { name: /Save Two-Wheeler/i }));

    expect(
      await screen.findByText(/between 1 and 50 kg/i)
    ).toBeInTheDocument();

    await user.clear(payloadInput);
    await user.type(payloadInput, '30');
    await user.click(screen.getByRole('button', { name: /Save Two-Wheeler/i }));

    await waitFor(() => {
      expect(
        screen.getByText(/Two-wheeler vehicle details saved/i)
      ).toBeInTheDocument();
    });
    expect(vehicleState.payloadCapacityKg).toBe(30);
    expect(vehicleState.category).toBe(VEHICLE_CATEGORY_TWO_WHEELER);
  });
});
