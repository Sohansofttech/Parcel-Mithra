import apiClient from '@/services/api/apiClient';

const STORAGE_PROFILE_KEY = 'pm_demo_customer_profile_v1';
const STORAGE_ADDRESSES_KEY = 'pm_demo_customer_addresses_v1';

const DEFAULT_PROFILE = {
  fullName: 'Ananya Rao',
  email: 'ananya.rao@bengalurulogistics.in',
  phoneE164: '+919845012345',
  companyName: 'Kaveri Wholesale Traders',
  gstNumber: '29AABCK1234F1Z5',
  billingAddress: '42, 100 Feet Road, Indiranagar, Bengaluru 560038',
  defaultCity: 'Bengaluru',
  accountStatus: 'ACTIVE',
};

const DEFAULT_ADDRESSES = [
  {
    id: 'addr-1',
    label: 'Indiranagar Warehouse',
    contactName: 'Ananya Rao',
    contactPhone: '+919845012345',
    addressLine: '42, 100 Feet Road, Indiranagar',
    landmark: 'Near CMH Road Metro Station',
    city: 'Bengaluru',
    pincode: '560038',
    isDefault: true,
  },
  {
    id: 'addr-2',
    label: 'Peenya Distribution Hub',
    contactName: 'Ramesh Shetty',
    contactPhone: '+919900112233',
    addressLine: 'Plot 18, 2nd Phase, Peenya Industrial Area',
    landmark: 'Opposite KIADB Gate 3',
    city: 'Bengaluru',
    pincode: '560058',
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

function isEndpointUnavailable(error) {
  const status = error?.response?.status;
  return !error?.response || [401, 403, 404, 405, 501].includes(status);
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
    try {
      const { data } = await apiClient.put('/customers/me', payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const updated = { ...readLocal(STORAGE_PROFILE_KEY, DEFAULT_PROFILE), ...payload };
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
    try {
      const { data } = await apiClient.post('/customers/me/addresses', payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_ADDRESSES_KEY, DEFAULT_ADDRESSES);
        const newItem = { ...payload, id: `addr-${Date.now()}` };
        const next = payload.isDefault
          ? [...existing.map((a) => ({ ...a, isDefault: false })), newItem]
          : [...existing, newItem];
        writeLocal(STORAGE_ADDRESSES_KEY, next);
        return { data: newItem, isDemo: true };
      }
      throw error;
    }
  },

  async updateAddress(id, payload) {
    try {
      const { data } = await apiClient.put(`/customers/me/addresses/${id}`, payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_ADDRESSES_KEY, DEFAULT_ADDRESSES);
        const next = existing.map((addr) => {
          if (addr.id === id) return { ...addr, ...payload };
          return payload.isDefault ? { ...addr, isDefault: false } : addr;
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
