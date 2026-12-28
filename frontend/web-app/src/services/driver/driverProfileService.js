import apiClient from '@/services/api/apiClient';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { runDriverService } from './driverServiceHelper';

const VALID_AVAILABILITY_STATES = new Set(Object.values(DRIVER_AVAILABILITY));

export async function getProfile(options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/drivers/me'),
    sampleResolver: (store) => store.profile,
  });
}

export async function updateProfile(payload, options = {}) {
  const safePayload = {
    fullName: payload?.fullName?.trim(),
    phoneE164: payload?.phoneE164?.trim(),
    emergencyContact: payload?.emergencyContact?.trim(),
    operatingCity: payload?.operatingCity?.trim() || 'Bengaluru',
    preferredLanguage: payload?.preferredLanguage?.trim(),
  };

  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.put('/drivers/me', safePayload),
    sampleResolver: (store) => {
      store.profile = {
        ...store.profile,
        ...Object.fromEntries(
          Object.entries(safePayload).filter(([, value]) => value !== undefined)
        ),
      };
      return store.profile;
    },
  });
}

export async function updateAvailability(availabilityStatus, options = {}) {
  if (!VALID_AVAILABILITY_STATES.has(availabilityStatus)) {
    throw new Error(`Invalid driver availability status: ${availabilityStatus}`);
  }

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      apiClient.put('/drivers/availability', { availabilityStatus }),
    sampleResolver: (store) => {
      if (
        availabilityStatus === DRIVER_AVAILABILITY.ONLINE &&
        store.profile.kycStatus !== KYC_STATUS.APPROVED
      ) {
        throw new Error(
          'KYC verification must be APPROVED by operations before going ONLINE.'
        );
      }

      if (
        store.activeTrip &&
        availabilityStatus === DRIVER_AVAILABILITY.OFFLINE
      ) {
        throw new Error(
          'Cannot go OFFLINE while an active trip is in progress.'
        );
      }

      store.profile = {
        ...store.profile,
        availabilityStatus,
      };
      return store.profile;
    },
  });
}

export async function updateServiceAreas(payload, options = {}) {
  const safePayload = {
    serviceAreas: Array.isArray(payload?.serviceAreas) ? payload.serviceAreas : [],
    serviceRadiusKm: Number(payload?.serviceRadiusKm) || 5,
  };

  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.put('/drivers/service-areas', safePayload),
    sampleResolver: (store) => {
      store.profile = {
        ...store.profile,
        serviceAreas: [...safePayload.serviceAreas],
        serviceRadiusKm: safePayload.serviceRadiusKm,
      };
      return store.profile;
    },
  });
}

export async function getNotifications(options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/drivers/notifications'),
    sampleResolver: (store) => store.notifications,
  });
}

export async function markNotificationRead(notificationId, options = {}) {
  if (!notificationId) {
    throw new Error('Notification ID is required.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      apiClient.patch(`/drivers/notifications/${notificationId}/read`),
    sampleResolver: (store) => {
      const target = store.notifications.find((item) => item.id === notificationId);
      if (!target) {
        throw new Error(`Notification not found: ${notificationId}`);
      }
      target.isRead = true;
      target.readAt = new Date().toISOString();
      return target;
    },
  });
}

export async function updateBankDetails(payload, options = {}) {
  const safePayload = {
    accountHolderName: payload?.accountHolderName?.trim(),
    bankName: payload?.bankName?.trim(),
    accountNumberMasked: payload?.accountNumberMasked?.trim(),
    ifscCode: payload?.ifscCode?.trim()?.toUpperCase(),
    upiId: payload?.upiId?.trim() || '',
  };

  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.put('/drivers/bank-details', safePayload),
    sampleResolver: (store) => {
      const updatedBank = {
        ...store.profile.bankDetails,
        ...safePayload,
        verificationStatus: KYC_STATUS.PENDING,
      };
      store.profile = {
        ...store.profile,
        bankDetails: updatedBank,
      };
      store.onboarding = {
        ...store.onboarding,
        bankAccountHolder: updatedBank.accountHolderName,
        bankName: updatedBank.bankName,
        bankAccountMasked: updatedBank.accountNumberMasked,
        bankIfscCode: updatedBank.ifscCode,
        bankUpiId: updatedBank.upiId,
      };
      return store.profile;
    },
  });
}

export async function getDriverReviews(options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/drivers/reviews'),
    sampleResolver: (store) => store.reviews || [],
  });
}
