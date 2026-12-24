import apiClient from '@/services/api/apiClient';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';

const STORAGE_DRIVER_KEY = 'pm_demo_driver_profile_v1';
const STORAGE_DOCS_KEY = 'pm_demo_driver_docs_v1';

const DEFAULT_DRIVER = {
  fullName: 'Mahesh Gowda',
  email: 'mahesh.gowda@partner.parcelmithra.in',
  phoneE164: '+919740054321',
  licenseNumber: 'KA03-20210045892',
  licenseExpiryDate: '2029-08-14',
  operatingCity: 'Bengaluru',
  availabilityStatus: DRIVER_AVAILABILITY.OFFLINE,
  kycStatus: KYC_STATUS.PENDING,
  ratingAvg: 4.82,
  completedTripsCount: 148,
  emergencyContact: '+919845567890',
  onboardingCompleted: true,
};

const DEFAULT_DOCUMENTS = [
  {
    type: 'DRIVING_LICENSE',
    label: 'Driving License (Commercial / LMV-TR)',
    description: 'Front and back scan showing valid expiry date',
    fileName: 'KA03_DL_MaheshGowda.pdf',
    status: KYC_STATUS.APPROVED,
    uploadedAt: '2026-12-10',
  },
  {
    type: 'AADHAAR_PAN',
    label: 'Government ID (Aadhaar / PAN)',
    description: 'Identity verification matching driver profile name',
    fileName: 'Aadhaar_Masked_Mahesh.pdf',
    status: KYC_STATUS.PENDING,
    uploadedAt: '2026-12-20',
  },
  {
    type: 'POLICE_VERIFICATION',
    label: 'Police Verification Certificate',
    description: 'Bengaluru City Police clearance certificate (optional for initial onboarding)',
    fileName: '',
    status: KYC_STATUS.NOT_SUBMITTED,
    uploadedAt: '',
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

function isEndpointUnavailable(error) {
  const status = error?.response?.status;
  return !error?.response || [401, 403, 404, 405, 501].includes(status);
}

export const driverService = {
  async getProfile() {
    try {
      const { data } = await apiClient.get('/drivers/me');
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(STORAGE_DRIVER_KEY, DEFAULT_DRIVER), isDemo: true };
      }
      throw error;
    }
  },

  async updateProfile(payload) {
    try {
      const { data } = await apiClient.put('/drivers/me', payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const updated = { ...readLocal(STORAGE_DRIVER_KEY, DEFAULT_DRIVER), ...payload };
        writeLocal(STORAGE_DRIVER_KEY, updated);
        return { data: updated, isDemo: true };
      }
      throw error;
    }
  },

  async submitOnboarding(payload) {
    try {
      const { data } = await apiClient.post('/drivers/onboarding', payload);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const updated = {
          ...readLocal(STORAGE_DRIVER_KEY, DEFAULT_DRIVER),
          ...payload,
          onboardingCompleted: true,
          kycStatus: KYC_STATUS.PENDING,
        };
        writeLocal(STORAGE_DRIVER_KEY, updated);
        return { data: updated, isDemo: true };
      }
      throw error;
    }
  },

  async updateAvailability(availabilityStatus) {
    try {
      const { data } = await apiClient.put('/drivers/availability', { availabilityStatus });
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const updated = { ...readLocal(STORAGE_DRIVER_KEY, DEFAULT_DRIVER), availabilityStatus };
        writeLocal(STORAGE_DRIVER_KEY, updated);
        return { data: updated, isDemo: true };
      }
      throw error;
    }
  },

  async getDocuments() {
    try {
      const { data } = await apiClient.get('/drivers/me/documents');
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(STORAGE_DOCS_KEY, DEFAULT_DOCUMENTS), isDemo: true };
      }
      throw error;
    }
  },

  async uploadDocument(docType, file) {
    try {
      const formData = new FormData();
      formData.append('type', docType);
      formData.append('file', file);
      const { data } = await apiClient.post('/drivers/me/documents', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_DOCS_KEY, DEFAULT_DOCUMENTS);
        const today = new Date().toISOString().slice(0, 10);
        const next = existing.map((doc) =>
          doc.type === docType
            ? { ...doc, fileName: file.name, status: KYC_STATUS.PENDING, uploadedAt: today }
            : doc
        );
        writeLocal(STORAGE_DOCS_KEY, next);
        return { data: next.find((d) => d.type === docType), isDemo: true };
      }
      throw error;
    }
  },
};
