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

export const ROUTES = Object.freeze({
  HOME: '/',
  LOGIN: '/auth/login',
  REGISTER: '/auth/register',
  CUSTOMER: '/customer',
  DRIVER: '/driver',
  ADMIN: '/super-admin',
  ADMIN_LEGACY: '/admin',
  SUPER_ADMIN_DASHBOARD: '/super-admin/dashboard',
  SUPER_ADMIN_CUSTOMERS: '/super-admin/customers',
  SUPER_ADMIN_DRIVERS: '/super-admin/drivers',
  SUPER_ADMIN_VEHICLES: '/super-admin/vehicles',
  SUPER_ADMIN_BOOKINGS: '/super-admin/bookings',
  SUPER_ADMIN_KYC: '/super-admin/kyc',
  SUPER_ADMIN_ZONES: '/super-admin/service-zones',
  SUPER_ADMIN_CATEGORIES: '/super-admin/vehicle-categories',
  SUPER_ADMIN_SUPPORT: '/super-admin/support',
  SUPER_ADMIN_NOTIFICATIONS: '/super-admin/notifications',
  SUPER_ADMIN_SETTINGS: '/super-admin/settings',
  SUPER_ADMIN_PROFILE: '/super-admin/profile',
  UNAUTHORIZED: '/unauthorized',
});

export function getPortalRouteForRole(role) {
  switch (role) {
    case ROLES.SUPER_ADMIN:
      return ROUTES.SUPER_ADMIN_DASHBOARD;
    case ROLES.DRIVER:
      return ROUTES.DRIVER;
    case ROLES.CUSTOMER:
    default:
      return ROUTES.CUSTOMER;
  }
}
