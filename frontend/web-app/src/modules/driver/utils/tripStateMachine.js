import { BOOKING_STATUS } from '@/constants/appConstants';

/**
 * 6-stage Driver Trip workflow mapped to backend BookingStatus constants.
 * NOTE: `HEADING_TO_PICKUP` is an intermediate driver UI/sub-state; confirm with
 * Member 5 / backend whether it becomes an enum value in BookingStatus.java or
 * remains a sub-step timestamp under `DRIVER_ASSIGNED`.
 */
export const HEADING_TO_PICKUP_STATUS = 'HEADING_TO_PICKUP';

export const TRIP_STAGES = Object.freeze([
  {
    key: 'ACCEPTED',
    status: BOOKING_STATUS.DRIVER_ASSIGNED,
    label: 'Accepted',
    description: 'Delivery assigned to your two-wheeler',
    timestampKey: 'acceptedAt',
  },
  {
    key: 'GOING_TO_PICKUP',
    status: HEADING_TO_PICKUP_STATUS,
    label: 'Going to Pickup',
    description: 'Heading toward pickup stop',
    timestampKey: HEADING_TO_PICKUP_STATUS,
  },
  {
    key: 'ARRIVED',
    status: BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
    label: 'Arrived',
    description: 'Arrived at pickup location',
    timestampKey: BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
  },
  {
    key: 'PICKED_UP',
    status: BOOKING_STATUS.LOADING,
    aliases: ['PICKED_UP'],
    label: 'Picked Up',
    description: 'Parcel loaded and secured on two-wheeler',
    timestampKey: BOOKING_STATUS.LOADING,
  },
  {
    key: 'IN_TRANSIT',
    status: BOOKING_STATUS.IN_TRANSIT,
    aliases: [BOOKING_STATUS.ARRIVED_DROP],
    label: 'In Transit',
    description: 'En route to drop-off stop',
    timestampKey: BOOKING_STATUS.IN_TRANSIT,
  },
  {
    key: 'DELIVERED',
    status: BOOKING_STATUS.COMPLETED,
    label: 'Delivered',
    description: 'Proof of Delivery verified and completed',
    timestampKey: BOOKING_STATUS.COMPLETED,
  },
]);

const TRANSITION_LABELS = Object.freeze({
  [HEADING_TO_PICKUP_STATUS]: 'Start Heading to Pickup',
  [BOOKING_STATUS.DRIVER_ARRIVED_PICKUP]: 'Mark Arrived at Pickup',
  [BOOKING_STATUS.LOADING]: 'Confirm Parcel Picked Up',
  PICKED_UP: 'Confirm Parcel Picked Up',
  [BOOKING_STATUS.IN_TRANSIT]: 'Start Transit to Drop',
  [BOOKING_STATUS.ARRIVED_DROP]: 'Mark Arrived at Drop',
  [BOOKING_STATUS.COMPLETED]: 'Complete Delivery (Submit POD)',
});

const FORWARD_ORDER = [
  HEADING_TO_PICKUP_STATUS,
  BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
  BOOKING_STATUS.LOADING,
  'PICKED_UP',
  BOOKING_STATUS.IN_TRANSIT,
  BOOKING_STATUS.ARRIVED_DROP,
  BOOKING_STATUS.COMPLETED,
];

export function getStageIndex(status) {
  if (!status) return -1;
  return TRIP_STAGES.findIndex(
    (stage) => stage.status === status || stage.aliases?.includes(status)
  );
}

/**
 * Returns ONLY transitions explicitly permitted by `serverAllowedTransitions`.
 * Never synthesizes or unlocks transitions client-side.
 */
export function getAllowedTransitions(currentStatus, serverAllowedTransitions) {
  if (!currentStatus || !Array.isArray(serverAllowedTransitions)) {
    return [];
  }
  return serverAllowedTransitions.filter(Boolean);
}

export function getPrimaryNextTransition(currentStatus, serverAllowedTransitions) {
  const allowed = getAllowedTransitions(currentStatus, serverAllowedTransitions);
  if (allowed.length === 0) {
    return null;
  }

  for (const candidate of FORWARD_ORDER) {
    if (allowed.includes(candidate)) {
      return {
        nextStatus: candidate,
        label: TRANSITION_LABELS[candidate] || `Advance to ${candidate}`,
        requiresPod: candidate === BOOKING_STATUS.COMPLETED,
      };
    }
  }

  return null;
}

export function canCancelTrip(currentStatus, serverAllowedTransitions) {
  const allowed = getAllowedTransitions(currentStatus, serverAllowedTransitions);
  return allowed.includes(BOOKING_STATUS.CANCELLED_BY_DRIVER);
}
