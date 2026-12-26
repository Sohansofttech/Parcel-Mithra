export const ROLES = Object.freeze({
  CUSTOMER: 'CUSTOMER',
  DRIVER: 'DRIVER',
  SUPER_ADMIN: 'SUPER_ADMIN',
});

export const BOOKING_STATUS = Object.freeze({
  DRAFT: 'DRAFT',
  REQUESTED: 'REQUESTED',
  SEARCHING_DRIVER: 'SEARCHING_DRIVER',
  DRIVER_ASSIGNED: 'DRIVER_ASSIGNED',
  DRIVER_ARRIVED_PICKUP: 'DRIVER_ARRIVED_PICKUP',
  LOADING: 'LOADING',
  IN_TRANSIT: 'IN_TRANSIT',
  ARRIVED_DROP: 'ARRIVED_DROP',
  COMPLETED: 'COMPLETED',
  CANCELLED_BY_CUSTOMER: 'CANCELLED_BY_CUSTOMER',
  CANCELLED_BY_DRIVER: 'CANCELLED_BY_DRIVER',
  CANCELLED_BY_ADMIN: 'CANCELLED_BY_ADMIN',
  EXPIRED: 'EXPIRED',
});

export const ROUTES = Object.freeze({
  HOME: '/',
  LOGIN: '/auth/login',
  REGISTER: '/auth/register',
  CUSTOMER: '/customer',
  DRIVER: '/driver',
  ADMIN: '/admin',
  UNAUTHORIZED: '/unauthorized',
});

export const DRIVER_AVAILABILITY = Object.freeze({
  OFFLINE: 'OFFLINE',
  ONLINE: 'ONLINE',
  ON_TRIP: 'ON_TRIP',
});

export const KYC_STATUS = Object.freeze({
  NOT_SUBMITTED: 'NOT_SUBMITTED',
  PENDING: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED',
});

export const VEHICLE_CATEGORY_TWO_WHEELER = 'TWO_WHEELER';

export const TWO_WHEELER_TYPES = Object.freeze([
  'SCOOTER',
  'MOTORCYCLE',
  'ELECTRIC_TWO_WHEELER',
]);

export const EARNING_ENTRY_TYPE = Object.freeze({
  TRIP_PAYOUT: 'TRIP_PAYOUT',
  PLATFORM_COMMISSION: 'PLATFORM_COMMISSION',
  BONUS: 'BONUS',
  ADJUSTMENT: 'ADJUSTMENT',
  PENALTY: 'PENALTY',
  WITHDRAWAL: 'WITHDRAWAL',
});

export const DRIVER_ROUTES = Object.freeze({
  dashboard: '/driver',
  profile: '/driver/profile',
  onboarding: '/driver/onboarding',
  vehicle: '/driver/vehicle',
  requests: '/driver/requests',
  jobDetail: '/driver/requests/:jobId',
  active: '/driver/active',
  earnings: '/driver/earnings',
  notifications: '/driver/notifications',
});

export const BENGALURU_SERVICE_ZONES = Object.freeze([
  'Indiranagar',
  'Koramangala',
  'HSR Layout',
  'Whitefield',
  'Jayanagar',
  'Malleswaram',
  'Electronic City',
  'MG Road',
]);
