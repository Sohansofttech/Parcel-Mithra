import apiClient from '@/services/api/apiClient';

/**
 * Publishes real device GPS coordinates for an active delivery owned by the
 * authenticated driver to {@code POST /api/v1/tracking/driver-location}.
 */
export async function publishDriverLocation({
  bookingId,
  latitude,
  longitude,
  headingDeg = null,
  speedKmph = null,
  accuracyM = null,
}) {
  const { data } = await apiClient.post('/tracking/driver-location', {
    bookingId,
    latitude,
    longitude,
    headingDeg,
    speedKmph,
    accuracyM,
  });
  return data?.data ?? data;
}
