import apiClient from '@/services/api/apiClient';
import { TWO_WHEELER_CATEGORIES } from '@/constants/appConstants';
import {
  assertWritableInPreview,
  DEMO_CUSTOMER_ADDRESSES,
  DEMO_CUSTOMER_PROFILE,
  isCustomerPreviewEnabled,
} from '@/utils/customerPreview';

const STORAGE_PROFILE_KEY = 'pm_demo_customer_profile_v2';
const STORAGE_ADDRESSES_KEY = 'pm_demo_customer_addresses_v2';

const DEFAULT_PROFILE = {
  fullName: 'Ananya Rao',
  email: 'ananya.rao@bengalurulogistics.in',
  phone: '+919845012345',
  accountStatus: 'ACTIVE',
  customerType: 'BUSINESS',
  companyName: 'Kaveri Wholesale Traders',
  gstNumber: '29AABCK1234F1Z5',
  billingAddress: '42, 100 Feet Road, Indiranagar, Bengaluru 560038',
  defaultCity: 'Bengaluru',
};

const DEFAULT_ADDRESSES = [
  {
    id: 'addr-1',
    label: 'Indiranagar Warehouse',
    addressLine: '42, 100 Feet Road, Indiranagar',
    landmark: 'Near CMH Road Metro Station',
    city: 'Bengaluru',
    state: 'Karnataka',
    postalCode: '560038',
    contactName: 'Ananya Rao',
    contactPhone: '+919845012345',
    latitude: 12.978369,
    longitude: 77.640836,
    googlePlaceId: '',
    isDefault: true,
  },
  {
    id: 'addr-2',
    label: 'Peenya Distribution Hub',
    addressLine: 'Plot 18, 2nd Phase, Peenya Industrial Area',
    landmark: 'Opposite KIADB Gate 3',
    city: 'Bengaluru',
    state: 'Karnataka',
    postalCode: '560058',
    contactName: 'Ramesh Shetty',
    contactPhone: '+919900112233',
    latitude: 13.028513,
    longitude: 77.519676,
    googlePlaceId: '',
    isDefault: false,
  },
];

function readLocal(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

function writeLocal(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota errors in restricted environments
  }
}

/**
 * Only fall back to local demo state when the endpoint itself is not reachable
 * or not implemented (network error, 404, 405, 501).
 * Never mask authentication/authorization errors (401/403).
 */
function isEndpointUnavailable(error) {
  if (!import.meta.env.DEV) {
    return false;
  }
  const status = error?.response?.status;
  return !error?.response || [404, 405, 501].includes(status);
}

function toUpdateProfilePayload(payload) {
  return {
    customerType: payload.customerType || undefined,
    companyName: payload.companyName ?? '',
    gstNumber: payload.gstNumber ?? '',
    billingAddress: payload.billingAddress ?? '',
    defaultCity: payload.defaultCity,
  };
}

function toAddressPayload(payload) {
  return {
    label: payload.label,
    addressLine: payload.addressLine,
    landmark: payload.landmark || null,
    city: payload.city,
    state: payload.state || 'Karnataka',
    postalCode: payload.postalCode || null,
    contactName: payload.contactName || null,
    contactPhone: payload.contactPhone || null,
    latitude: Number(payload.latitude),
    longitude: Number(payload.longitude),
    googlePlaceId: payload.googlePlaceId || null,
    isDefault: Boolean(payload.isDefault),
  };
}

const EMPTY_BOOKINGS_PAGE = {
  items: [],
  page: 0,
  size: 20,
  totalElements: 0,
  totalPages: 0,
  hasNext: false,
  hasPrevious: false,
};

export const customerService = {
  async getProfile() {
    if (isCustomerPreviewEnabled()) {
      return { data: DEMO_CUSTOMER_PROFILE, isDemo: true, isPreview: true };
    }
    try {
      const { data } = await apiClient.get('/customers/me');
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(STORAGE_PROFILE_KEY, DEFAULT_PROFILE), isDemo: true };
      }
      throw error;
    }
  },

  async updateProfile(payload) {
    assertWritableInPreview();
    const requestBody = toUpdateProfilePayload(payload);
    try {
      const { data } = await apiClient.put('/customers/me', requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const updated = {
          ...readLocal(STORAGE_PROFILE_KEY, DEFAULT_PROFILE),
          ...requestBody,
        };
        writeLocal(STORAGE_PROFILE_KEY, updated);
        return { data: updated, isDemo: true };
      }
      throw error;
    }
  },

  async getSavedAddresses() {
    if (isCustomerPreviewEnabled()) {
      return { data: DEMO_CUSTOMER_ADDRESSES, isDemo: true, isPreview: true };
    }
    try {
      const { data } = await apiClient.get('/customers/me/addresses');
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(STORAGE_ADDRESSES_KEY, DEFAULT_ADDRESSES), isDemo: true };
      }
      throw error;
    }
  },

  async createAddress(payload) {
    assertWritableInPreview();
    const requestBody = toAddressPayload(payload);
    try {
      const { data } = await apiClient.post('/customers/me/addresses', requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_ADDRESSES_KEY, DEFAULT_ADDRESSES);
        const newItem = { ...requestBody, id: `addr-${Date.now()}` };
        const next = requestBody.isDefault
          ? [...existing.map((a) => ({ ...a, isDefault: false })), newItem]
          : [...existing, newItem];
        writeLocal(STORAGE_ADDRESSES_KEY, next);
        return { data: newItem, isDemo: true };
      }
      throw error;
    }
  },

  async updateAddress(id, payload) {
    assertWritableInPreview();
    const requestBody = toAddressPayload(payload);
    try {
      const { data } = await apiClient.put(`/customers/me/addresses/${id}`, requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_ADDRESSES_KEY, DEFAULT_ADDRESSES);
        const next = existing.map((addr) => {
          if (addr.id === id) return { ...addr, ...requestBody };
          return requestBody.isDefault ? { ...addr, isDefault: false } : addr;
        });
        writeLocal(STORAGE_ADDRESSES_KEY, next);
        return { data: next.find((a) => a.id === id), isDemo: true };
      }
      throw error;
    }
  },

  async getVehicleCategories() {
    if (isCustomerPreviewEnabled()) {
      return { data: TWO_WHEELER_CATEGORIES, isDemo: true, isPreview: true };
    }
    try {
      const { data } = await apiClient.get('/vehicles/categories');
      return { data: data?.data ?? data ?? TWO_WHEELER_CATEGORIES, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: TWO_WHEELER_CATEGORIES, isDemo: true };
      }
      throw error;
    }
  },

  async createQuote(payload) {
    assertWritableInPreview();
    const { data } = await apiClient.post('/customers/quotes', {
      pickupLatitude: Number(payload.pickupLatitude),
      pickupLongitude: Number(payload.pickupLongitude),
      dropLatitude: Number(payload.dropLatitude),
      dropLongitude: Number(payload.dropLongitude),
      vehicleCategory: payload.vehicleCategory,
    });
    return { data: data?.data ?? data, isDemo: false };
  },

  async createBooking(payload) {
    assertWritableInPreview();
    const { data } = await apiClient.post('/customers/bookings', payload);
    return { data: data?.data ?? data, isDemo: false };
  },

  async getBookings({ page = 0, size = 20 } = {}) {
    if (isCustomerPreviewEnabled()) {
      return { data: { ...EMPTY_BOOKINGS_PAGE, page, size }, isDemo: true, isPreview: true };
    }
    try {
      const { data } = await apiClient.get('/customers/bookings', { params: { page, size } });
      return { data: data?.data ?? data ?? { ...EMPTY_BOOKINGS_PAGE, page, size }, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: { ...EMPTY_BOOKINGS_PAGE, page, size }, isDemo: true };
      }
      throw error;
    }
  },

  async getBookingById(id) {
    if (isCustomerPreviewEnabled()) {
      throw new Error('Booking details lookup is unavailable in Development Preview Mode.');
    }
    const { data } = await apiClient.get(`/customers/bookings/${id}`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async getBookingTracking(bookingId) {
    if (!bookingId) {
      throw new Error('Booking ID is required.');
    }
    if (isCustomerPreviewEnabled()) {
      return { data: null, isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.get(`/customers/bookings/${bookingId}/tracking`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async requestDeliveryOtp(bookingId) {
    assertWritableInPreview();
    if (!bookingId) {
      throw new Error('Booking ID is required to request a delivery OTP.');
    }
    const { data } = await apiClient.post(`/customers/bookings/${bookingId}/delivery-otp`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async cancelBooking(id, reason) {
    assertWritableInPreview();
    const { data } = await apiClient.post(`/customers/bookings/${id}/cancel`, {
      reason: reason?.trim() || null,
    });
    return { data: data?.data ?? data, isDemo: false };
  },

  async deleteAddress(id) {
    assertWritableInPreview();
    try {
      await apiClient.delete(`/customers/me/addresses/${id}`);
      return { isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_ADDRESSES_KEY, DEFAULT_ADDRESSES);
        const next = existing.filter((addr) => addr.id !== id);
        writeLocal(STORAGE_ADDRESSES_KEY, next);
        return { isDemo: true };
      }
      throw error;
    }
  },
};
