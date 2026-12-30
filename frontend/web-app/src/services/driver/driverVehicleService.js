import apiClient from '@/services/api/apiClient';
import {
  KYC_STATUS,
  TWO_WHEELER_TYPES,
  VEHICLE_CATEGORY_TWO_WHEELER,
} from '@/constants/appConstants';
import { runDriverService } from './driverServiceHelper';

function sanitizeTwoWheelerPayload(payload) {
  if (payload?.category && payload.category !== VEHICLE_CATEGORY_TWO_WHEELER) {
    throw new Error(
      'Only TWO_WHEELER vehicles are supported in the Driver Partner Portal.'
    );
  }

  if (
    payload?.twoWheelerType &&
    !TWO_WHEELER_TYPES.includes(payload.twoWheelerType)
  ) {
    throw new Error(
      `Unsupported two-wheeler type: ${payload.twoWheelerType}`
    );
  }

  return {
    ...payload,
    category: VEHICLE_CATEGORY_TWO_WHEELER,
  };
}

export async function getVehicle() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/vehicles'),
  });
}

export async function saveVehicle(payload) {
  const safePayload = sanitizeTwoWheelerPayload(payload || {});

  return runDriverService({
    liveRequest: () =>
      safePayload.id
        ? apiClient.put(`/driver/vehicles/${safePayload.id}`, safePayload)
        : apiClient.post('/driver/vehicles', safePayload),
  });
}
