import { beforeEach, describe, expect, it, vi } from 'vitest';
import apiClient from '@/services/api/apiClient';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  KYC_STATUS,
  VEHICLE_CATEGORY_TWO_WHEELER,
} from '@/constants/appConstants';
import {
  assertDevSampleModeAllowed,
  isDriverSampleModeEnabled,
  resetDriverSampleStore,
} from '@/services/driver/driverMockData';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverOnboardingService from '@/services/driver/driverOnboardingService';
import * as driverVehicleService from '@/services/driver/driverVehicleService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverEarningsService from '@/services/driver/driverEarningsService';

vi.mock('@/services/api/apiClient', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
  },
}));

describe('driverMockData & sample mode guardrails', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    resetDriverSampleStore({ DEV: true });
  });

  it('throws "Live backend API required" when sample data is requested in production', () => {
    expect(() => assertDevSampleModeAllowed({ DEV: false })).toThrow(
      /Live backend API required/i
    );
    expect(() =>
      isDriverSampleModeEnabled({
        DEV: false,
        VITE_USE_DRIVER_SAMPLE_DATA: 'true',
      })
    ).toThrow(/Live backend API required/i);
    expect(isDriverSampleModeEnabled({ DEV: false })).toBe(false);
  });

  it('returns sample data with isSampleData: true in DEV mode', async () => {
    const { data, isSampleData } = await driverProfileService.getProfile({
      env: { DEV: true },
    });

    expect(isSampleData).toBe(true);
    expect(data.operatingCity).toBe('Bengaluru');
    expect(data.serviceAreas).toContain('Indiranagar');
  });

  it('calls apiClient and returns isSampleData: false when VITE_USE_DRIVER_SAMPLE_DATA is "false"', async () => {
    apiClient.get.mockResolvedValueOnce({
      data: {
        success: true,
        data: { id: 'live-drv-1', operatingCity: 'Bengaluru' },
      },
    });

    const { data, isSampleData } = await driverProfileService.getProfile({
      env: { DEV: true, VITE_USE_DRIVER_SAMPLE_DATA: 'false' },
    });

    expect(apiClient.get).toHaveBeenCalledWith('/drivers/me');
    expect(isSampleData).toBe(false);
    expect(data).toEqual({ id: 'live-drv-1', operatingCity: 'Bengaluru' });
  });

  it('validates onboarding document uploads and never approves KYC client-side', async () => {
    const invalidFile = new File(['hello'], 'notes.txt', { type: 'text/plain' });
    await expect(
      driverOnboardingService.uploadDocument('identityProof', invalidFile, {
        env: { DEV: true },
      })
    ).rejects.toThrow(/Unsupported file format/i);

    const validFile = new File(['%PDF-1.4'], 'dl.pdf', {
      type: 'application/pdf',
    });
    const result = await driverOnboardingService.uploadDocument(
      'drivingLicense',
      validFile,
      { env: { DEV: true } }
    );

    expect(result.isSampleData).toBe(true);
    expect(result.data.status).toBe(KYC_STATUS.PENDING);
    expect(result.data.status).not.toBe(KYC_STATUS.APPROVED);
    expect(result.data.fileName).toBe('dl.pdf');
  });

  it('locks vehicle service strictly to TWO_WHEELER', async () => {
    await expect(
      driverVehicleService.saveVehicle(
        { category: 'MINI_TRUCK_7FT', registrationNumber: 'KA01AB1234' },
        { env: { DEV: true } }
      )
    ).rejects.toThrow(/TWO_WHEELER/i);

    const saved = await driverVehicleService.saveVehicle(
      { twoWheelerType: 'SCOOTER', make: 'Honda', model: 'Activa 6G' },
      { env: { DEV: true } }
    );
    expect(saved.data.category).toBe(VEHICLE_CATEGORY_TWO_WHEELER);
    expect(saved.data.twoWheelerType).toBe('SCOOTER');
  });

  it('enforces job workflow transitions, POD requirements, and earnings ledger updates', async () => {
    const accepted = await driverJobService.acceptJob('offer-blr-901', {
      env: { DEV: true },
    });
    expect(accepted.data.status).toBe(BOOKING_STATUS.DRIVER_ASSIGNED);

    const active = await driverJobService.getActiveTrip({ env: { DEV: true } });
    const tripId = active.data.id;

    await expect(
      driverJobService.transitionTripStatus(
        tripId,
        BOOKING_STATUS.COMPLETED,
        {},
        { env: { DEV: true } }
      )
    ).rejects.toThrow(/not permitted/i);

    await driverJobService.transitionTripStatus(tripId, 'HEADING_TO_PICKUP', {}, { env: { DEV: true } });
    await driverJobService.transitionTripStatus(tripId, BOOKING_STATUS.DRIVER_ARRIVED_PICKUP, {}, { env: { DEV: true } });

    await expect(
      driverJobService.transitionTripStatus(tripId, BOOKING_STATUS.LOADING, {}, { env: { DEV: true } })
    ).rejects.toThrow(/Pickup Code/i);

    await driverJobService.transitionTripStatus(
      tripId,
      BOOKING_STATUS.LOADING,
      { pickupCode: '4821' },
      { env: { DEV: true } }
    );
    await driverJobService.transitionTripStatus(tripId, BOOKING_STATUS.IN_TRANSIT, {}, { env: { DEV: true } });

    await expect(
      driverJobService.submitProofOfDelivery(
        tripId,
        { handoverReference: 'POD-123' },
        { env: { DEV: true } }
      )
    ).rejects.toThrow(/photo or recipient signature/i);

    const completed = await driverJobService.submitProofOfDelivery(
      tripId,
      {
        recipientName: 'Priya Deshmukh',
        handoverReference: 'POD-8841-9910',
        cashCollectedConfirmed: true,
        signatureDataUrl: 'data:image/png;base64,iVBORw0KGgo=',
      },
      { env: { DEV: true } }
    );

    expect(completed.data.status).toBe(BOOKING_STATUS.COMPLETED);

    const profileAfter = await driverProfileService.getProfile({ env: { DEV: true } });
    expect(profileAfter.data.availabilityStatus).toBe(DRIVER_AVAILABILITY.ONLINE);

    const summary = await driverEarningsService.getEarningsSummary({}, { env: { DEV: true } });
    expect(summary.isSampleData).toBe(true);
    expect(summary.data.grossTripPayoutsInr).toBeGreaterThan(0);
  });
});
