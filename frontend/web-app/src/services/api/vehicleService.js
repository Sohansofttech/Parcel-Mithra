import apiClient from '@/services/api/apiClient';
import { KYC_STATUS } from '@/constants/appConstants';

const STORAGE_VEHICLES_KEY = 'pm_demo_vehicles_v2';
const STORAGE_VEHICLE_DOCS_KEY = 'pm_demo_vehicle_docs_v1';

const DEFAULT_VEHICLES = [
  {
    id: 'veh-1',
    categoryId: '',
    registrationNumber: 'KA-01-AB-4821',
    make: 'Honda',
    model: 'Activa 6G',
    manufactureYear: 2023,
    payloadCapacityKg: 25.0,
    complianceStatus: KYC_STATUS.PENDING,
    isAvailable: false,
    isActive: true,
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
    // Ignore storage errors
  }
}

/**
 * Never mask 401/403 authentication or authorization errors as missing endpoints.
 */
function isEndpointUnavailable(error) {
  const status = error?.response?.status;
  return !error?.response || [404, 405, 501].includes(status);
}

function toVehiclePayload(payload) {
  return {
    categoryId: payload.categoryId,
    registrationNumber: payload.registrationNumber.trim().toUpperCase(),
    make: payload.make?.trim() || null,
    model: payload.model?.trim() || null,
    manufactureYear: payload.manufactureYear ? Number(payload.manufactureYear) : null,
    payloadCapacityKg: Number(payload.payloadCapacityKg),
    isAvailable: payload.isAvailable ?? undefined,
  };
}

export const vehicleService = {
  async getCategories() {
    try {
      const { data } = await apiClient.get('/vehicles/categories');
      return { data: data?.data ?? data ?? [], isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: [], isDemo: true };
      }
      throw error;
    }
  },

  async getVehicles() {
    try {
      const { data } = await apiClient.get('/vehicles');
      return { data: data?.data ?? data ?? [], isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(STORAGE_VEHICLES_KEY, DEFAULT_VEHICLES), isDemo: true };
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
        const list = readLocal(STORAGE_VEHICLES_KEY, DEFAULT_VEHICLES);
        return { data: list.find((v) => v.id === id) || null, isDemo: true };
      }
      throw error;
    }
  },

  async registerVehicle(payload) {
    const requestBody = toVehiclePayload(payload);
    try {
      const { data } = await apiClient.post('/vehicles', requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_VEHICLES_KEY, DEFAULT_VEHICLES);
        const created = {
          ...requestBody,
          id: `veh-${Date.now()}`,
          complianceStatus: KYC_STATUS.PENDING,
          isAvailable: false,
          isActive: true,
        };
        writeLocal(STORAGE_VEHICLES_KEY, [created, ...existing]);
        return { data: created, isDemo: true };
      }
      throw error;
    }
  },

  async updateVehicle(id, payload) {
    const requestBody = toVehiclePayload(payload);
    try {
      const { data } = await apiClient.put(`/vehicles/${id}`, requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_VEHICLES_KEY, DEFAULT_VEHICLES);
        const next = existing.map((v) =>
          v.id === id ? { ...v, ...requestBody, isAvailable: v.isAvailable } : v
        );
        writeLocal(STORAGE_VEHICLES_KEY, next);
        return { data: next.find((v) => v.id === id), isDemo: true };
      }
      throw error;
    }
  },

  async getDocuments(vehicleId) {
    try {
      const { data } = await apiClient.get(`/vehicles/${vehicleId}/documents`);
      return { data: data?.data ?? data ?? [], isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const all = readLocal(STORAGE_VEHICLE_DOCS_KEY, {});
        return { data: all[vehicleId] || [], isDemo: true };
      }
      throw error;
    }
  },

  async registerDocument(vehicleId, { documentType, file, expiryDate }) {
    const metadataPayload = {
      documentType,
      fileName: file.name,
      mimeType: file.type,
      fileSizeBytes: file.size,
      expiryDate: expiryDate || null,
    };

    try {
      const { data } = await apiClient.post(`/vehicles/${vehicleId}/documents`, metadataPayload);
      const doc = data?.data ?? data;

      let uploadedToStorage = false;
      if (doc?.signedUploadUrl) {
        const putRes = await fetch(doc.signedUploadUrl, {
          method: 'PUT',
          headers: { 'Content-Type': file.type },
          body: file,
        });
        if (!putRes.ok) {
          throw new Error('Document metadata was saved, but file upload to Storage failed.');
        }
        uploadedToStorage = true;
      }

      return { data: doc, uploadedToStorage, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const all = readLocal(STORAGE_VEHICLE_DOCS_KEY, {});
        const existing = all[vehicleId] || [];
        const created = {
          id: `vdoc-${Date.now()}`,
          vehicleId,
          documentType,
          storageBucket: 'vehicle-documents',
          storagePath: `vehicles/${vehicleId}/${documentType}/${file.name}`,
          mimeType: file.type,
          fileSizeBytes: file.size,
          expiryDate: expiryDate || null,
          verificationStatus: KYC_STATUS.PENDING,
          rejectionReason: null,
          signedUploadUrl: null,
        };
        all[vehicleId] = [created, ...existing];
        writeLocal(STORAGE_VEHICLE_DOCS_KEY, all);
        return { data: created, uploadedToStorage: false, isDemo: true };
      }
      throw error;
    }
  },

  async getDocumentDownloadUrl(vehicleId, docId) {
    const { data } = await apiClient.get(`/vehicles/${vehicleId}/documents/${docId}/download`);
    return data?.data ?? data;
  },
};
