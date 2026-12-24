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

export const VEHICLE_CATEGORIES = Object.freeze([
  { value: 'TWO_WHEELER', label: 'Two Wheeler (Up to 20 kg)', maxKg: 20 },
  { value: 'THREE_WHEELER', label: 'Three Wheeler (Up to 500 kg)', maxKg: 500 },
  { value: 'MINI_TRUCK_7FT', label: 'Mini Truck 7ft (Up to 750 kg)', maxKg: 750 },
  { value: 'MINI_TRUCK_8FT', label: 'Mini Truck 8ft (Up to 1,200 kg)', maxKg: 1200 },
  { value: 'PICKUP_14FT', label: 'Pickup 14ft (Up to 3,500 kg)', maxKg: 3500 },
]);

export const COMPLIANCE_STATUS = Object.freeze({
  COMPLIANT: 'COMPLIANT',
  EXPIRING_SOON: 'EXPIRING_SOON',
  NON_COMPLIANT: 'NON_COMPLIANT',
  PENDING_REVIEW: 'PENDING_REVIEW',
});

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
