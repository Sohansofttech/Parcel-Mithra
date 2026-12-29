import apiClient from '@/services/api/apiClient';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';

const STORAGE_DRIVER_KEY = 'pm_demo_driver_profile_v2';
const STORAGE_DOCS_KEY = 'pm_demo_driver_docs_v2';

export const DRIVER_DOCUMENT_CATALOG = Object.freeze([
  {
    documentType: 'DRIVING_LICENSE_FRONT',
    label: 'Driving License (Front)',
    description: 'Clear front scan of commercial / LMV-TR driving license',
  },
  {
    documentType: 'DRIVING_LICENSE_BACK',
    label: 'Driving License (Back)',
    description: 'Clear back scan showing validity and endorsements',
  },
  {
    documentType: 'AADHAAR_MASKED',
    label: 'Masked Aadhaar Card',
    description: 'Masked Aadhaar PDF/image matching profile name',
  },
  {
    documentType: 'PAN_CARD',
    label: 'PAN Card',
    description: 'Permanent Account Number card for payout compliance',
  },
  {
    documentType: 'SELFIE_LIVE',
    label: 'Live Partner Selfie',
    description: 'Recent clear portrait photo for identity verification',
  },
  {
    documentType: 'POLICE_VERIFICATION',
    label: 'Police Verification Certificate',
    description: 'Bengaluru City Police clearance certificate',
  },
  {
    documentType: 'BANK_PROOF',
    label: 'Bank Account Proof',
    description: 'Cancelled cheque or passbook front page for payouts',
  },
]);

const DEFAULT_DRIVER = {
  fullName: 'Mahesh Gowda',
  email: 'mahesh.gowda@partner.parcelmithra.in',
  phone: '+919740054321',
  accountStatus: 'ACTIVE',
  licenseNumber: 'KA03-20210045892',
  licenseExpiryDate: '2029-08-14',
  operatingCity: 'Bengaluru',
  availabilityStatus: DRIVER_AVAILABILITY.OFFLINE,
  kycStatus: KYC_STATUS.PENDING,
  ratingAvg: 4.82,
  completedTripsCount: 148,
  isActive: true,
};

const DEFAULT_DOCUMENTS = [];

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
 * Never treat 401 or 403 as missing endpoints.
 */
function isEndpointUnavailable(error) {
  const status = error?.response?.status;
  return !error?.response || [404, 405, 501].includes(status);
}

function toDriverPayload(payload) {
  return {
    licenseNumber: payload.licenseNumber?.trim() || null,
    licenseExpiryDate: payload.licenseExpiryDate || null,
    operatingCity: payload.operatingCity.trim(),
  };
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
    const requestBody = toDriverPayload(payload);
    try {
      const { data } = await apiClient.put('/drivers/me', requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const updated = { ...readLocal(STORAGE_DRIVER_KEY, DEFAULT_DRIVER), ...requestBody };
        writeLocal(STORAGE_DRIVER_KEY, updated);
        return { data: updated, isDemo: true };
      }
      throw error;
    }
  },

  async submitOnboarding(payload) {
    const requestBody = {
      licenseNumber: payload.licenseNumber.trim(),
      licenseExpiryDate: payload.licenseExpiryDate,
      operatingCity: payload.operatingCity.trim(),
    };
    try {
      const { data } = await apiClient.post('/drivers/onboarding', requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const existing = readLocal(STORAGE_DRIVER_KEY, DEFAULT_DRIVER);
        const updated = {
          ...existing,
          ...requestBody,
          kycStatus: existing.kycStatus === KYC_STATUS.APPROVED ? KYC_STATUS.APPROVED : KYC_STATUS.PENDING,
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
      return { data: data?.data ?? data ?? [], isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readLocal(STORAGE_DOCS_KEY, DEFAULT_DOCUMENTS), isDemo: true };
      }
      throw error;
    }
  },

  async registerDocument({ documentType, file, expiryDate }) {
    const metadataPayload = {
      documentType,
      fileName: file.name,
      mimeType: file.type,
      fileSizeBytes: file.size,
      expiryDate: expiryDate || null,
    };

    try {
      const { data } = await apiClient.post('/drivers/me/documents', metadataPayload);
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
        const existing = readLocal(STORAGE_DOCS_KEY, DEFAULT_DOCUMENTS);
        const created = {
          id: `ddoc-${Date.now()}`,
          documentType,
          storageBucket: 'driver-documents',
          storagePath: `drivers/demo/${documentType}/${file.name}`,
          mimeType: file.type,
          fileSizeBytes: file.size,
          expiryDate: expiryDate || null,
          verificationStatus: KYC_STATUS.PENDING,
          rejectionReason: null,
          signedUploadUrl: null,
        };
        const next = [created, ...existing.filter((d) => d.documentType !== documentType)];
        writeLocal(STORAGE_DOCS_KEY, next);
        return { data: created, uploadedToStorage: false, isDemo: true };
      }
      throw error;
    }
  },

  async getDocumentDownloadUrl(documentId) {
    const { data } = await apiClient.get(`/drivers/me/documents/${documentId}/download`);
    return data?.data ?? data;
  },
};
