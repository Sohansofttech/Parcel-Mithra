import apiClient from '@/services/api/apiClient';
import { COMPLIANCE_STATUS } from '@/constants/appConstants';

const STORAGE_VEHICLES_KEY = 'pm_demo_vehicles_v1';

const DEFAULT_VEHICLES = [
  {
    id: 'veh-1',
    registrationNumber: 'KA-01-AB-4821',
    category: 'MINI_TRUCK_7FT',
    makeModel: 'Tata Ace Gold',
    payloadCapacityKg: 750,
    city: 'Bengaluru',
    ownerName: 'Mahesh Gowda',
    rcNumber: 'RC-KA01-2022-88412',
    rcExpiryDate: '2032-05-19',
    insuranceProvider: 'ICICI Lombard Commercial',
    insuranceExpiryDate: '2027-03-31',
    fitnessExpiryDate: '2027-06-15',
    permitType: 'Karnataka State Goods Permit',
    complianceStatus: COMPLIANCE_STATUS.COMPLIANT,
    isActive: true,
  },
  {
    id: 'veh-2',
    registrationNumber: 'KA-05-MJ-9104',
    category: 'THREE_WHEELER',
    makeModel: 'Piaggio Ape Xtra LDX',
    payloadCapacityKg: 500,
    city: 'Bengaluru',
    ownerName: 'Suresh Babu',
    rcNumber: 'RC-KA05-2021-33109',
    rcExpiryDate: '2031-11-04',
    insuranceProvider: 'Bajaj Allianz General',
    insuranceExpiryDate: '2027-01-12',
    fitnessExpiryDate: '2027-01-20',
    permitType: 'Bengaluru Urban Permit',
    complianceStatus: COMPLIANCE_STATUS.EXPIRING_SOON,
    isActive: true,
  },
];

function readLocal() {
  try {
    const raw = localStorage.getItem(STORAGE_VEHICLES_KEY);
    return raw ? JSON.parse(raw) : DEFAULT_VEHICLES;
  } catch {
    return DEFAULT_VEHICLES;
  }
}

function writeLocal(value) {
  try {
    localStorage.setItem(STORAGE_VEHICLES_KEY, JSON.stringify(value));
  } catch {
    // Ignore storage errors
  }
}

function isEndpointUnavailable(error) {
  const status = error?.response?.status;
  return !error?.response || [401, 403, 404, 405, 501].includes(status);
}

export const vehicleService = {
  async getVehicles() {
    try {
      const { data } = await apiClient.get('/vehicles');
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(), isDemo: true };
      }
      throw error;
    }
  },

  async getVehicleById(id) {
    try {
      const { data } = await apiClient.get(`/vehicles/${id}`);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const list = readLocal();
        const found = list.find((v) => v.id === id) || null;
        return { data: found, isDemo: true };
      }
      throw error;
    }
  },

  async registerVehicle(payload) {
    try {
      const { data } = await apiClient.post('/vehicles', payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal();
        const created = {
          ...payload,
          id: `veh-${Date.now()}`,
          complianceStatus: COMPLIANCE_STATUS.PENDING_REVIEW,
          isActive: true,
        };
        const next = [created, ...existing];
        writeLocal(next);
        return { data: created, isDemo: true };
      }
      throw error;
    }
  },

  async updateVehicle(id, payload) {
    try {
      const { data } = await apiClient.put(`/vehicles/${id}`, payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal();
        const next = existing.map((v) => (v.id === id ? { ...v, ...payload } : v));
        writeLocal(next);
        return { data: next.find((v) => v.id === id), isDemo: true };
      }
      throw error;
    }
  },
};
