import { BOOKING_STATUS } from '@/constants/appConstants';

export const ACTIVE_BOOKING_STATUSES = new Set([
  BOOKING_STATUS.REQUESTED,
  BOOKING_STATUS.SEARCHING_DRIVER,
  BOOKING_STATUS.DRIVER_ASSIGNED,
  BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
  BOOKING_STATUS.LOADING,
  BOOKING_STATUS.IN_TRANSIT,
  BOOKING_STATUS.ARRIVED_DROP,
]);

export const CANCELLABLE_BOOKING_STATUSES = new Set([
  BOOKING_STATUS.DRAFT,
  BOOKING_STATUS.REQUESTED,
  BOOKING_STATUS.SEARCHING_DRIVER,
]);

export function getBookingStatusTone(status) {
  if (status === BOOKING_STATUS.COMPLETED) return 'success';
  if (status === BOOKING_STATUS.EXPIRED || String(status || '').startsWith('CANCELLED_')) {
    return 'danger';
  }
  if (ACTIVE_BOOKING_STATUSES.has(status)) return 'info';
  return 'neutral';
}

export function getStopAddress(stops, stopType) {
  if (!Array.isArray(stops)) return '—';
  const match = stops.find((s) => s.stopType === stopType);
  return match?.addressLine || '—';
}

export function getStop(stops, stopType) {
  if (!Array.isArray(stops)) return null;
  return stops.find((s) => s.stopType === stopType) || null;
}
