import { BOOKING_STATUS, LOCAL_CUSTOMER_DEMO_MODE, ROLES } from '@/constants/appConstants';
import { getRegisteredAccessToken } from '@/services/api/apiClient';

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
    // Ignore sessionStorage errors
  }
}

/**
 * Returns true ONLY on localhost in development mode when the user has not
 * signed in with a real Supabase session (or when VITE_CUSTOMER_PREVIEW=true).
 * Always returns false in production builds and whenever an access token exists.
 */
export async function isLocalCustomerPreviewSession() {
  if (import.meta.env.DEV !== true) {
    return false;
  }
  if (isCustomerPreviewEnabled()) {
    return true;
  }
  if (import.meta.env.MODE === 'test' || import.meta.env.VITEST) {
    return false;
  }
  if (!LOCAL_CUSTOMER_DEMO_MODE || isCustomerPreviewDismissed()) {
    return false;
  }
  const token = await getRegisteredAccessToken();
  return !token;
}

const PREVIEW_PROFILE_KEY = 'pm_preview_customer_profile_v1';
const PREVIEW_ADDRESSES_KEY = 'pm_preview_customer_addresses_v1';

export function readPreviewProfile() {
  try {
    const raw = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem(PREVIEW_PROFILE_KEY) : null;
    return raw ? JSON.parse(raw) : { ...DEMO_CUSTOMER_PROFILE };
  } catch {
    return { ...DEMO_CUSTOMER_PROFILE };
  }
}

export function writePreviewProfile(next) {
  try {
    if (typeof sessionStorage !== 'undefined') {
      sessionStorage.setItem(PREVIEW_PROFILE_KEY, JSON.stringify(next));
    }
  } catch {
    // Ignore sessionStorage errors
  }
}

export function readPreviewAddresses() {
  try {
    const raw = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem(PREVIEW_ADDRESSES_KEY) : null;
    return raw ? JSON.parse(raw) : DEMO_CUSTOMER_ADDRESSES.map((a) => ({ ...a }));
  } catch {
    return DEMO_CUSTOMER_ADDRESSES.map((a) => ({ ...a }));
  }
}

export function writePreviewAddresses(next) {
  try {
    if (typeof sessionStorage !== 'undefined') {
      sessionStorage.setItem(PREVIEW_ADDRESSES_KEY, JSON.stringify(next));
    }
  } catch {
    // Ignore sessionStorage errors
  }
}

const PREVIEW_BOOKINGS_KEY = 'pm_demo_customer_bookings_v1';

export const SEED_PREVIEW_BOOKINGS = [
  {
    bookingId: 'demo-bk-1001',
    bookingNumber: 'PM-2026-1001',
    status: BOOKING_STATUS.IN_TRANSIT,
    vehicleCategory: 'SCOOTER',
    goodsDescription: 'Electronics spare parts box (Demo)',
    estimatedWeightKg: 4.5,
    estimatedDistanceKm: 7.4,
    estimatedDurationMin: 24,
    quotedAmountInr: 104.37,
    currency: 'INR',
    paymentStatus: 'PAID',
    createdAt: new Date(Date.now() - 45 * 60 * 1000).toISOString(),
    stops: [
      {
        stopId: 'demo-stop-1',
        stopType: 'PICKUP',
        sequenceOrder: 0,
        addressLine: '42, 100 Feet Road, Indiranagar, Bengaluru',
        landmark: 'Near CMH Road Metro Station',
        contactName: 'Demo Customer',
        contactPhone: '+919000000000',
        latitude: 12.978369,
        longitude: 77.640836,
      },
      {
        stopId: 'demo-stop-2',
        stopType: 'DROP',
        sequenceOrder: 1,
        addressLine: '80 Feet Road, Koramangala 4th Block, Bengaluru',
        landmark: 'Opposite Sony World Signal',
        contactName: 'Vikram Nair (Demo)',
        contactPhone: '+919880112233',
        latitude: 12.935192,
        longitude: 77.62448,
      },
    ],
  },
  {
    bookingId: 'demo-bk-1000',
    bookingNumber: 'PM-2026-1000',
    status: BOOKING_STATUS.COMPLETED,
    vehicleCategory: 'MOTORCYCLE',
    goodsDescription: 'Legal documents envelope (Demo)',
    estimatedWeightKg: 0.8,
    estimatedDistanceKm: 4.8,
    estimatedDurationMin: 18,
    quotedAmountInr: 68.25,
    currency: 'INR',
    paymentStatus: 'PAID',
    createdAt: new Date(Date.now() - 26 * 60 * 60 * 1000).toISOString(),
    stops: [
      {
        stopId: 'demo-stop-3',
        stopType: 'PICKUP',
        sequenceOrder: 0,
        addressLine: 'MG Road Metro Station, Bengaluru',
        landmark: 'Gate B',
        contactName: 'Demo Customer',
        contactPhone: '+919000000000',
        latitude: 12.975526,
        longitude: 77.60679,
      },
      {
        stopId: 'demo-stop-4',
        stopType: 'DROP',
        sequenceOrder: 1,
        addressLine: 'HSR Layout Sector 2, 27th Main Road, Bengaluru',
        landmark: 'Near BDA Complex',
        contactName: 'Meera Iyer (Demo)',
        contactPhone: '+919845099887',
        latitude: 12.912118,
        longitude: 77.644554,
      },
    ],
  },
];

export function readPreviewBookings() {
  try {
    const raw =
      (typeof sessionStorage !== 'undefined' && sessionStorage.getItem(PREVIEW_BOOKINGS_KEY)) ||
      (typeof localStorage !== 'undefined' && localStorage.getItem(PREVIEW_BOOKINGS_KEY));
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) return parsed;
    }
  } catch {
    // Ignore storage read errors
  }
  return SEED_PREVIEW_BOOKINGS.map((b) => ({ ...b }));
}

export function writePreviewBookings(next) {
  try {
    const serialized = JSON.stringify(next);
    if (typeof sessionStorage !== 'undefined') {
      sessionStorage.setItem(PREVIEW_BOOKINGS_KEY, serialized);
    }
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(PREVIEW_BOOKINGS_KEY, serialized);
    }
  } catch {
    // Ignore storage write errors
  }
}

export function buildPreviewTracking(booking) {
  if (!booking) return null;
  const createdAt = booking.createdAt || new Date(Date.now() - 45 * 60 * 1000).toISOString();
  const isCompleted = booking.status === BOOKING_STATUS.COMPLETED;
  const isCancelled =
    booking.status === BOOKING_STATUS.CANCELLED_BY_CUSTOMER ||
    booking.status === BOOKING_STATUS.CANCELLED_BY_DRIVER ||
    booking.status === BOOKING_STATUS.CANCELLED_BY_ADMIN;

  return {
    bookingId: booking.bookingId,
    bookingNumber: booking.bookingNumber,
    status: booking.status,
    vehicleCategory: booking.vehicleCategory || 'SCOOTER',
    estimatedDistanceKm: booking.estimatedDistanceKm ?? 7.4,
    estimatedDurationMin: booking.estimatedDurationMin ?? 24,
    startedAt: createdAt,
    completedAt: isCompleted ? new Date(Date.now() - 15 * 60 * 1000).toISOString() : null,
    driver: isCancelled
      ? null
      : {
          driverName: 'Ravi Kumar (Demo Driver)',
          ratingAvg: 4.8,
          vehicleRegistrationNumber: 'KA01DEMO1234',
          vehicleMake: 'Honda',
          vehicleModel: 'Activa 6G',
        },
    stops: (booking.stops || []).map((s, idx) => ({
      ...s,
      arrivedAt: idx === 0 || isCompleted ? createdAt : null,
      completedAt: idx === 0 || isCompleted ? createdAt : null,
    })),
    events: [
      {
        eventId: 'demo-ev-1',
        eventType: 'BOOKING_CREATED (DEMO)',
        createdAt,
        notes: 'Demo booking created in local preview.',
      },
      ...(!isCancelled
        ? [
            {
              eventId: 'demo-ev-2',
              eventType: 'DRIVER_ASSIGNED (DEMO)',
              createdAt: new Date(new Date(createdAt).getTime() + 5 * 60 * 1000).toISOString(),
              notes: 'Sample two-wheeler partner Ravi Kumar assigned.',
            },
            {
              eventId: 'demo-ev-3',
              eventType: isCompleted ? 'DELIVERY_COMPLETED (DEMO)' : 'IN_TRANSIT (DEMO)',
              createdAt: new Date(new Date(createdAt).getTime() + 12 * 60 * 1000).toISOString(),
              notes: isCompleted
                ? 'Sample shipment marked delivered.'
                : 'Sample shipment en route to delivery location (no live GPS in preview).',
            },
          ]
        : []),
    ],
    latestLocation: null,
    isDemo: true,
  };
}
