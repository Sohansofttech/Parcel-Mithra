import apiClient from '@/services/api/apiClient';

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

export const customerService = {
  async getProfile() {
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

  async deleteAddress(id) {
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
