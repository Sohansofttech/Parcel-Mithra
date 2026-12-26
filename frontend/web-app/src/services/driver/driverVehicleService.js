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

export async function getVehicle(options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/vehicles'),
    sampleResolver: (store) => store.vehicle,
  });
}

export async function saveVehicle(payload, options = {}) {
  const safePayload = sanitizeTwoWheelerPayload(payload || {});

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      safePayload.id
        ? apiClient.put(`/vehicles/${safePayload.id}`, safePayload)
        : apiClient.post('/vehicles', safePayload),
    sampleResolver: (store) => {
      const registrationChanged =
        safePayload.registrationNumber &&
        safePayload.registrationNumber !== store.vehicle.registrationNumber;

      store.vehicle = {
        ...store.vehicle,
        ...safePayload,
        category: VEHICLE_CATEGORY_TWO_WHEELER,
        verificationStatus: registrationChanged
          ? KYC_STATUS.PENDING
          : store.vehicle.verificationStatus,
      };
      return store.vehicle;
    },
  });
}
