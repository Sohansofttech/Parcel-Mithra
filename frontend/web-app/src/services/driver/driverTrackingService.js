import apiClient from '@/services/api/apiClient';
import { runDriverService } from './driverServiceHelper';

export async function reportDriverLocation(payload) {
  if (!payload?.bookingId) {
    throw new Error('Active booking ID is required to report GPS location.');
  }
  const latitude = Number(payload.latitude);
  const longitude = Number(payload.longitude);
  if (!Number.isFinite(latitude) || latitude < -90 || latitude > 90) {
    throw new Error('Valid device latitude is required.');
  }
  if (!Number.isFinite(longitude) || longitude < -180 || longitude > 180) {
    throw new Error('Valid device longitude is required.');
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.post('/tracking/driver-location', {
        bookingId: payload.bookingId,
        latitude,
        longitude,
        headingDeg: payload.headingDeg ?? null,
        speedKmph: payload.speedKmph ?? null,
        accuracyM: payload.accuracyM ?? null,
      }),
  });
}
