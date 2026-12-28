import { ROLES } from '@/constants/appConstants';

/**
 * Temporary development-only Customer Portal preview mode.
 *
 * SECURITY:
 * - Strictly requires `env.DEV === true`.
 * - In production builds (`import.meta.env.DEV === false`), ALWAYS returns `false`,
 *   even if `VITE_CUSTOMER_PREVIEW=true` is set.
 * - Never grants DRIVER or SUPER_ADMIN access.
 */
export function isCustomerPreviewEnabled(env = import.meta.env) {
  if (env?.DEV !== true) {
    return false;
  }
  return String(env?.VITE_CUSTOMER_PREVIEW || '').trim().toLowerCase() === 'true';
}

export const DEMO_CUSTOMER_USER = Object.freeze({
  id: 'demo-customer-preview',
  email: 'demo.customer@parcelmithra.local',
  fullName: 'Demo Customer (Preview)',
  phone: '+919000000000',
  role: ROLES.CUSTOMER,
  roles: [ROLES.CUSTOMER],
  isPreview: true,
});

export const DEMO_CUSTOMER_PROFILE = Object.freeze({
  fullName: 'Demo Customer (Preview)',
  email: 'demo.customer@parcelmithra.local',
  phone: '+919000000000',
  accountStatus: 'ACTIVE',
  customerType: 'BUSINESS',
  companyName: 'Demo Parcel Shippers',
  gstNumber: '29DEMO00000A1Z5',
  billingAddress: '100 Feet Road, Indiranagar, Bengaluru 560038 (Demo)',
  defaultCity: 'Bengaluru',
});

export const DEMO_CUSTOMER_ADDRESSES = Object.freeze([
  Object.freeze({
    id: 'demo-addr-1',
    label: 'Demo Indiranagar Hub',
    addressLine: '100 Feet Road, Indiranagar',
    landmark: 'Near Metro Station',
    city: 'Bengaluru',
    state: 'Karnataka',
    postalCode: '560038',
    contactName: 'Demo Customer',
    contactPhone: '+919000000000',
    latitude: 12.978369,
    longitude: 77.640836,
    googlePlaceId: '',
    isDefault: true,
  }),
  Object.freeze({
    id: 'demo-addr-2',
    label: 'Demo Koramangala Drop',
    addressLine: '80 Feet Road, 4th Block, Koramangala',
    landmark: 'Near Sony World Signal',
    city: 'Bengaluru',
    state: 'Karnataka',
    postalCode: '560034',
    contactName: 'Demo Receiver',
    contactPhone: '+919000000001',
    latitude: 12.935193,
    longitude: 77.624481,
    googlePlaceId: '',
    isDefault: false,
  }),
]);

export function assertWritableInPreview(env = import.meta.env) {
  if (isCustomerPreviewEnabled(env)) {
    throw new Error('Write operations are disabled in Development Preview Mode.');
  }
}

const PREVIEW_DISMISSED_KEY = 'pm_customer_preview_dismissed_v1';

export function isCustomerPreviewDismissed() {
  try {
    return typeof sessionStorage !== 'undefined' && sessionStorage.getItem(PREVIEW_DISMISSED_KEY) === 'true';
  } catch {
    return false;
  }
}

export function setCustomerPreviewDismissed(dismissed) {
  try {
    if (typeof sessionStorage === 'undefined') return;
    if (dismissed) {
      sessionStorage.setItem(PREVIEW_DISMISSED_KEY, 'true');
    } else {
      sessionStorage.removeItem(PREVIEW_DISMISSED_KEY);
    }
  } catch {
    // Ignore storage access errors in restricted environments
  }
}
