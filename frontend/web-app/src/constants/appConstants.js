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

export const KYC_STATUS = Object.freeze({
  NOT_SUBMITTED: 'NOT_SUBMITTED',
  PENDING: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED',
});

export const DRIVER_AVAILABILITY = Object.freeze({
  OFFLINE: 'OFFLINE',
  ONLINE: 'ONLINE',
  ON_TRIP: 'ON_TRIP',
});

export const COMPLIANCE_STATUS = Object.freeze({
  NOT_SUBMITTED: 'NOT_SUBMITTED',
  PENDING: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED',
});

export const VEHICLE_DOCUMENT_TYPES = Object.freeze([
  { value: 'RC', label: 'Registration Certificate (RC)' },
  { value: 'INSURANCE', label: 'Commercial Insurance' },
  { value: 'PERMIT', label: 'Goods Permit' },
  { value: 'FITNESS', label: 'Fitness Certificate' },
  { value: 'PUC', label: 'Pollution Under Control (PUC)' },
]);

export const ROUTES = Object.freeze({
  HOME: '/',
  LOGIN: '/auth/login',
  REGISTER: '/auth/register',
  CUSTOMER: '/customer',
  CUSTOMER_PROFILE: '/customer/profile',
  CUSTOMER_ADDRESSES: '/customer/addresses',
  CUSTOMER_SETTINGS: '/customer/settings',
  DRIVER: '/driver',
  DRIVER_PROFILE: '/driver/profile',
  DRIVER_ONBOARDING: '/driver/onboarding',
  DRIVER_VEHICLE: '/driver/vehicle',
  DRIVER_SETTINGS: '/driver/settings',
  ADMIN: '/admin',
  ADMIN_VEHICLES: '/admin/vehicles',
  ADMIN_SETTINGS: '/admin/settings',
  UNAUTHORIZED: '/unauthorized',
});
