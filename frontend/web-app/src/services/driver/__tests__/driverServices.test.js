import { beforeEach, describe, expect, it, vi } from 'vitest';
import apiClient from '@/services/api/apiClient';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  KYC_STATUS,
  VEHICLE_CATEGORY_TWO_WHEELER,
} from '@/constants/appConstants';
import { unwrapApiResponse } from '@/services/driver/driverServiceHelper';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverOnboardingService from '@/services/driver/driverOnboardingService';
import * as driverVehicleService from '@/services/driver/driverVehicleService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as driverTrackingService from '@/services/driver/driverTrackingService';

vi.mock('@/services/api/apiClient', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
  },
}));

describe('live driver services & storage upload flows', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, status: 200 }));
  });

  it('unwraps ApiResponse payloads cleanly including null data envelopes', () => {
    expect(
      unwrapApiResponse({
        data: { success: true, message: 'No vehicle registered yet' },
      })
    ).toBeNull();
    expect(
      unwrapApiResponse({
        data: { success: true, data: { id: 'veh-1' } },
      })
    ).toEqual({ id: 'veh-1' });
  });

  it('calls GET /driver/me and returns isSampleData: false', async () => {
    apiClient.get.mockResolvedValueOnce({
      data: {
        success: true,
        data: { id: 'live-drv-1', operatingCity: 'Bengaluru' },
      },
    });

    const { data, isSampleData } = await driverProfileService.getProfile();

    expect(apiClient.get).toHaveBeenCalledWith('/driver/me');
    expect(isSampleData).toBe(false);
    expect(data).toEqual({ id: 'live-drv-1', operatingCity: 'Bengaluru' });
  });

  it('verifies a six-digit delivery completion OTP through the authenticated backend', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: { success: true, data: { bookingId: 'trip-901', verified: true } },
    });

    const result = await driverJobService.verifyDeliveryOtp('trip-901', '123456');

    expect(apiClient.post).toHaveBeenCalledWith('/driver/trips/trip-901/verify-delivery-otp', { otp: '123456' });
    expect(result.data).toEqual({ bookingId: 'trip-901', verified: true });
    await expect(driverJobService.verifyDeliveryOtp('trip-901', '12345')).rejects.toThrow(/6-digit/i);
    await expect(driverJobService.verifyDeliveryOtp('', '123456')).rejects.toThrow(/Trip ID/i);
  });

  it('uploads onboarding document in two steps (signed upload URL + binary PUT + confirm) and stays PENDING', async () => {
    const invalidFile = new File(['hello'], 'notes.txt', { type: 'text/plain' });
    await expect(
      driverOnboardingService.uploadDocument('identityProof', invalidFile)
    ).rejects.toThrow(/Unsupported file|JPEG, PNG, or PDF|Invalid/i);

    apiClient.post
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: {
            storageBucket: 'driver-documents',
            storagePath: 'user-1/drivingLicense-uuid.pdf',
            uploadUrl: 'https://nhhfccgxdngwkgklyfhh.supabase.co/storage/v1/object/upload/sign/driver-documents/user-1/drivingLicense-uuid.pdf?token=abc',
            status: KYC_STATUS.PENDING,
          },
        },
      })
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: {
            type: 'drivingLicense',
            fileName: 'drivingLicense-uuid.pdf',
            storagePath: 'user-1/drivingLicense-uuid.pdf',
            status: KYC_STATUS.PENDING,
          },
        },
      });

    const validFile = new File(['%PDF-1.4'], 'dl.pdf', {
      type: 'application/pdf',
    });
    const result = await driverOnboardingService.uploadDocument(
      'drivingLicense',
      validFile
    );

    expect(apiClient.post).toHaveBeenNthCalledWith(1, '/driver/documents/upload-url', {
      documentType: 'drivingLicense',
      fileName: 'dl.pdf',
      mimeType: 'application/pdf',
      sizeBytes: validFile.size,
    });
    expect(global.fetch).toHaveBeenCalledWith(
      expect.stringContaining('/storage/v1/object/upload/sign/driver-documents/'),
      expect.objectContaining({
        method: 'PUT',
        body: validFile,
      })
    );
    expect(apiClient.post).toHaveBeenNthCalledWith(2, '/driver/documents/confirm', {
      documentType: 'drivingLicense',
      storagePath: 'user-1/drivingLicense-uuid.pdf',
    });
    expect(result.isSampleData).toBe(false);
    expect(result.data.status).toBe(KYC_STATUS.PENDING);
  });

  it('locks vehicle service strictly to TWO_WHEELER', async () => {
    await expect(
      driverVehicleService.saveVehicle({
        category: 'MINI_TRUCK_7FT',
        twoWheelerType: 'MINI_TRUCK_7FT',
        registrationNumber: 'KA01AB1234',
      })
    ).rejects.toThrow(/two-wheeler|TWO_WHEELER/i);

    apiClient.post.mockResolvedValueOnce({
      data: {
        success: true,
        data: {
          id: 'veh-1',
          category: VEHICLE_CATEGORY_TWO_WHEELER,
          twoWheelerType: 'SCOOTER',
        },
      },
    });

    const saved = await driverVehicleService.saveVehicle({
      twoWheelerType: 'SCOOTER',
      make: 'Honda',
      model: 'Activa 6G',
    });
    expect(apiClient.post).toHaveBeenCalledWith(
      '/driver/vehicles',
      expect.objectContaining({
        category: VEHICLE_CATEGORY_TWO_WHEELER,
        twoWheelerType: 'SCOOTER',
      })
    );
    expect(saved.data.category).toBe(VEHICLE_CATEGORY_TWO_WHEELER);
  });

  it('uploads POD photo and signature binary to signed URLs before posting /pod', async () => {
    const photoFile = new File(['jpg-bytes'], 'handover.jpg', { type: 'image/jpeg' });

    apiClient.post
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: {
            storagePath: 'drv-1/pod-trip-1-photo-1.jpg',
            uploadUrl: 'https://storage.example/upload/photo',
          },
        },
      })
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: {
            storagePath: 'drv-1/pod-trip-1-signature-1.png',
            uploadUrl: 'https://storage.example/upload/sig',
          },
        },
      })
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: { id: 'trip-1', status: BOOKING_STATUS.COMPLETED },
        },
      });

    const completed = await driverJobService.submitProofOfDelivery('trip-1', {
      recipientName: 'Priya Deshmukh',
      handoverReference: 'POD-8841-9910',
      cashCollectedConfirmed: true,
      photoFile,
      signatureDataUrl: 'data:image/png;base64,iVBORw0KGgo=',
    });

    expect(apiClient.post).toHaveBeenNthCalledWith(
      1,
      '/driver/trips/trip-1/pod/upload-url',
      expect.objectContaining({ artifactType: 'PHOTO', mimeType: 'image/jpeg' })
    );
    expect(apiClient.post).toHaveBeenNthCalledWith(
      2,
      '/driver/trips/trip-1/pod/upload-url',
      expect.objectContaining({ artifactType: 'SIGNATURE', mimeType: 'image/png' })
    );
    expect(apiClient.post).toHaveBeenNthCalledWith(3, '/driver/trips/trip-1/pod', {
      recipientName: 'Priya Deshmukh',
      handoverReference: 'POD-8841-9910',
      photoName: 'handover.jpg',
      photoStoragePath: 'drv-1/pod-trip-1-photo-1.jpg',
      signatureStoragePath: 'drv-1/pod-trip-1-signature-1.png',
      signatureDataUrl: null,
      cashCollectedConfirmed: true,
    });
    expect(completed.data.status).toBe(BOOKING_STATUS.COMPLETED);
  });

  it('falls back cleanly to POD metadata only when storage returns 503 STORAGE_NOT_CONFIGURED', async () => {
    const storageError = Object.assign(new Error('Service Unavailable'), {
      response: {
        status: 503,
        data: { errors: [{ code: 'STORAGE_NOT_CONFIGURED' }] },
      },
    });
    apiClient.post
      .mockRejectedValueOnce(storageError)
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: { id: 'trip-2', status: BOOKING_STATUS.COMPLETED },
        },
      });

    const completed = await driverJobService.submitProofOfDelivery('trip-2', {
      recipientName: 'Priya Deshmukh',
      handoverReference: 'POD-9012',
      signatureDataUrl: 'data:image/png;base64,iVBORw0KGgo=',
      cashCollectedConfirmed: false,
    });

    expect(completed.data.status).toBe(BOOKING_STATUS.COMPLETED);
    expect(apiClient.post).toHaveBeenNthCalledWith(
      2,
      '/driver/trips/trip-2/pod',
      expect.objectContaining({
        signatureStoragePath: null,
        signatureDataUrl: 'data:image/png;base64,iVBORw0KGgo=',
      })
    );
  });

  it('publishes device GPS coordinates to /tracking/driver-location and fetches live earnings', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: { success: true, data: { id: 'loc-1', bookingId: 'trip-1' } },
    });
    await driverTrackingService.reportDriverLocation({
      bookingId: 'trip-1',
      latitude: 12.9716,
      longitude: 77.5946,
      speedKmph: 24.5,
      accuracyM: 10,
    });
    expect(apiClient.post).toHaveBeenCalledWith('/tracking/driver-location', {
      bookingId: 'trip-1',
      latitude: 12.9716,
      longitude: 77.5946,
      headingDeg: null,
      speedKmph: 24.5,
      accuracyM: 10,
    });

    apiClient.get.mockResolvedValueOnce({
      data: {
        success: true,
        data: { grossTripPayoutsInr: 495, netEarningsInr: 420.75 },
      },
    });
    const summary = await driverEarningsService.getEarningsSummary({ period: 'all' });
    expect(apiClient.get).toHaveBeenCalledWith('/driver/earnings/summary', {
      params: { period: 'all' },
    });
    expect(summary.isSampleData).toBe(false);
    expect(summary.data.grossTripPayoutsInr).toBe(495);
  });

  it('updates availability to ONLINE via live PUT /driver/availability', async () => {
    apiClient.put.mockResolvedValueOnce({
      data: {
        success: true,
        data: { id: 'drv-1', availabilityStatus: DRIVER_AVAILABILITY.ONLINE },
      },
    });

    const res = await driverProfileService.updateAvailability(DRIVER_AVAILABILITY.ONLINE);
    expect(apiClient.put).toHaveBeenCalledWith('/driver/availability', {
      availabilityStatus: DRIVER_AVAILABILITY.ONLINE,
    });
    expect(res.data.availabilityStatus).toBe(DRIVER_AVAILABILITY.ONLINE);
  });
});
