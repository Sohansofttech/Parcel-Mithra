import apiClient from '@/services/api/apiClient';
import { DRIVER_AVAILABILITY } from '@/constants/appConstants';
import { runDriverService } from './driverServiceHelper';

const VALID_AVAILABILITY_STATES = new Set(Object.values(DRIVER_AVAILABILITY));

export async function applyAsDriver(payload) {
  const safePayload = {
    fullName: payload?.fullName?.trim(),
    phoneE164: payload?.phoneE164?.trim(),
    operatingCity: payload?.operatingCity?.trim() || 'Bengaluru',
    preferredLanguage: payload?.preferredLanguage?.trim() || 'English / Kannada',
    serviceAreas: Array.isArray(payload?.serviceAreas) ? payload.serviceAreas : [],
    twoWheelerOnlyAccepted: Boolean(payload?.twoWheelerOnlyAccepted),
  };

  if (!safePayload.twoWheelerOnlyAccepted) {
    throw new Error('Confirm you operate a two-wheeler delivery vehicle (max 50 kg payload).');
  }

  return runDriverService({
    liveRequest: () => apiClient.post('/driver/apply', safePayload),
  });
}

export async function getProfile() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/me'),
  });
}

export async function updateProfile(payload) {
  const safePayload = {
    fullName: payload?.fullName?.trim(),
    phoneE164: payload?.phoneE164?.trim(),
    emergencyContact: payload?.emergencyContact?.trim(),
    operatingCity: payload?.operatingCity?.trim() || 'Bengaluru',
    preferredLanguage: payload?.preferredLanguage?.trim(),
  };

  return runDriverService({
    liveRequest: () => apiClient.put('/driver/me', safePayload),
  });
}

export async function updateAvailability(availabilityStatus) {
  if (!VALID_AVAILABILITY_STATES.has(availabilityStatus)) {
    throw new Error(`Invalid driver availability status: ${availabilityStatus}`);
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.put('/driver/availability', { availabilityStatus }),
  });
}

export async function updateServiceAreas(payload) {
  const safePayload = {
    serviceAreas: Array.isArray(payload?.serviceAreas) ? payload.serviceAreas : [],
    serviceRadiusKm: Number(payload?.serviceRadiusKm) || 5,
  };

  return runDriverService({
    liveRequest: () => apiClient.put('/driver/service-areas', safePayload),
  });
}

export async function getNotifications() {
  return runDriverService({
    liveRequest: () => apiClient.get('/drivers/notifications'),
  });
}

export async function markNotificationRead(notificationId) {
  if (!notificationId) {
    throw new Error('Notification ID is required.');
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.patch(`/drivers/notifications/${notificationId}/read`),
  });
}

export async function updateBankDetails(payload) {
  const safePayload = {
    accountHolderName: payload?.accountHolderName?.trim(),
    bankName: payload?.bankName?.trim(),
    accountNumberMasked: payload?.accountNumberMasked?.trim(),
    ifscCode: payload?.ifscCode?.trim()?.toUpperCase(),
    upiId: payload?.upiId?.trim() || '',
  };

  return runDriverService({
    liveRequest: () => apiClient.put('/driver/bank-details', safePayload),
  });
}

export async function getDriverReviews() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/reviews'),
  });
}
