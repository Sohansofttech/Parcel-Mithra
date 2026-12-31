export const ROLES = Object.freeze({
  CUSTOMER: 'CUSTOMER',
  DRIVER: 'DRIVER',
  SUPER_ADMIN: 'SUPER_ADMIN',
});

const isLocalhost =
  typeof window !== 'undefined' &&
  (window.location.hostname === 'localhost' ||
    window.location.hostname === '127.0.0.1' ||
    window.location.hostname === '::1');

/**
 * Localhost-only preview mode enabling direct navigation across all portals and
 * Super Admin modules without showing `/auth/login`.
 *
 * SECURITY:
 * - Always forced to `false` in production builds (`import.meta.env.DEV === false`).
 * - Restricted to localhost hostnames (`localhost`, `127.0.0.1`, `::1`).
 * - Set `VITE_AUTH_REQUIRED=true` or `VITE_LOCAL_DEMO_MODE=false` to enforce login locally.
 * - Never bypasses Spring Security, Supabase RLS, or backend SUPER_ADMIN authorization.
 * - Never exposes real PII, KYC documents, tokens, or credentials without authentication.
 */
const isLocalAuthRequired =
  String(import.meta.env.VITE_AUTH_REQUIRED || '').toLowerCase() === 'true';
const isLocalDemoExplicitlyDisabled =
  String(import.meta.env.VITE_LOCAL_DEMO_MODE || '').toLowerCase() === 'false';

export const LOCAL_DEMO_MODE =
  import.meta.env.DEV &&
  isLocalhost &&
  !isLocalDemoExplicitlyDisabled &&
  !isLocalAuthRequired;

export const IS_DEV_DIRECT_PORTAL_MODE = LOCAL_DEMO_MODE;

/**
 * Localhost-only Customer Demo Mode.
 * Disabled whenever VITE_AUTH_REQUIRED=true, VITE_LOCAL_DEMO_MODE=false,
 * VITE_LOCAL_CUSTOMER_DEMO_MODE=false, or in production builds.
 */
export const LOCAL_CUSTOMER_DEMO_MODE =
  import.meta.env.DEV &&
  isLocalhost &&
  !isLocalAuthRequired &&
  !isLocalDemoExplicitlyDisabled &&
  String(import.meta.env.VITE_LOCAL_CUSTOMER_DEMO_MODE || 'true').toLowerCase() !== 'false';

/**
 * Read-only Super Admin dashboard and customer preview for local development.
 * Only these two UI routes bypass the frontend guard; backend preview APIs have
 * a separate dev-db + explicit flag + loopback gate, and production admin APIs remain protected.
 */
const localAdminPreviewSetting = String(import.meta.env.VITE_LOCAL_ADMIN_DASHBOARD_PREVIEW || '')
  .trim()
  .toLowerCase();
const localAuthRequired = String(import.meta.env.VITE_AUTH_REQUIRED || '').toLowerCase() === 'true';

// Explicit preview=true opts into the localhost read-only preview even when
// VITE_AUTH_REQUIRED is true. Otherwise auth-required mode disables preview.
export const LOCAL_ADMIN_DASHBOARD_PREVIEW =
  import.meta.env.DEV &&
  isLocalhost &&
  (localAdminPreviewSetting
    ? localAdminPreviewSetting === 'true'
    : !localAuthRequired);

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
  AUTH_CALLBACK: '/auth/callback',
  CUSTOMER: '/customer',
  CUSTOMER_BOOK: '/customer/book',
  CUSTOMER_BOOKINGS: '/customer/bookings',
  CUSTOMER_TRACKING: '/customer/tracking',
  CUSTOMER_PAYMENTS: '/customer/payments',
  CUSTOMER_NOTIFICATIONS: '/customer/notifications',
  CUSTOMER_PROFILE: '/customer/profile',
  CUSTOMER_ADDRESSES: '/customer/addresses',
  CUSTOMER_SUPPORT: '/customer/support',
  CUSTOMER_SETTINGS: '/customer/settings',
  DRIVER: '/driver',
  DRIVER_REGISTER: '/driver/register',
  DRIVER_APPLY: '/driver/apply',
  DRIVER_PROFILE: '/driver/profile',
  DRIVER_ONBOARDING: '/driver/onboarding',
  DRIVER_VEHICLE: '/driver/vehicle',
  DRIVER_SETTINGS: '/driver/settings',
  ADMIN: '/super-admin',
  ADMIN_LEGACY: '/admin',
  ADMIN_VEHICLES: '/super-admin/vehicles',
  ADMIN_SETTINGS: '/super-admin/settings',
  SUPER_ADMIN_DASHBOARD: '/super-admin/dashboard',
  SUPER_ADMIN_USERS: '/super-admin/users',
  SUPER_ADMIN_CUSTOMERS: '/super-admin/customers',
  SUPER_ADMIN_DRIVERS: '/super-admin/drivers',
  SUPER_ADMIN_LIVE_TRACKING: '/super-admin/live-tracking',
  SUPER_ADMIN_VEHICLES: '/super-admin/vehicles',
  SUPER_ADMIN_BOOKINGS: '/super-admin/bookings',
  SUPER_ADMIN_PAYMENTS: '/super-admin/payments',
  SUPER_ADMIN_PRICING: '/super-admin/pricing',
  SUPER_ADMIN_PAYOUTS: '/super-admin/payouts',
  SUPER_ADMIN_KYC: '/super-admin/kyc',
  SUPER_ADMIN_ZONES: '/super-admin/service-zones',
  SUPER_ADMIN_CATEGORIES: '/super-admin/vehicle-categories',
  SUPER_ADMIN_SUPPORT: '/super-admin/support',
  SUPER_ADMIN_NOTIFICATIONS: '/super-admin/notifications',
  SUPER_ADMIN_REPORTS: '/super-admin/reports',
  SUPER_ADMIN_AUDIT_LOGS: '/super-admin/audit-logs',
  SUPER_ADMIN_SETTINGS: '/super-admin/settings',
  SUPER_ADMIN_PROFILE: '/super-admin/profile',
  UNAUTHORIZED: '/unauthorized',
});

export const DRIVER_AVAILABILITY = Object.freeze({
  OFFLINE: 'OFFLINE',
  ONLINE: 'ONLINE',
  ON_TRIP: 'ON_TRIP',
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
  apply: '/driver/apply',
  dashboard: '/driver',
  profile: '/driver/profile',
  onboarding: '/driver/onboarding',
  vehicle: '/driver/vehicle',
  requests: '/driver/requests',
  jobDetail: '/driver/requests/:jobId',
  active: '/driver/active',
  earnings: '/driver/earnings',
  notifications: '/driver/notifications',
  support: '/driver/support',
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

export const MAX_TWO_WHEELER_PAYLOAD_KG = 50;

export const TWO_WHEELER_CATEGORIES = Object.freeze([
  Object.freeze({
    code: 'MOTORCYCLE',
    label: 'Motorcycle',
    description: 'Petrol/commuter motorcycles for fast parcel and document delivery.',
    maxPayloadKg: 25,
  }),
  Object.freeze({
    code: 'SCOOTER',
    label: 'Scooter',
    description: 'Urban scooters with footboard and rear box capacity for everyday parcels.',
    maxPayloadKg: 30,
  }),
  Object.freeze({
    code: 'ELECTRIC_TWO_WHEELER',
    label: 'Electric Two-Wheeler',
    description: 'Zero-emission electric bikes and scooters for eco-friendly city deliveries.',
    maxPayloadKg: 50,
  }),
]);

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
