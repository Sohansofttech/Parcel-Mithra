import apiClient from '@/services/api/apiClient';
import { KYC_STATUS } from '@/constants/appConstants';
import { runDriverService } from './driverServiceHelper';

export const ALLOWED_DOCUMENT_MIME_TYPES = Object.freeze([
  'image/jpeg',
  'image/png',
  'application/pdf',
]);

export const MAX_DOCUMENT_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB

export function validateOnboardingFile(file) {
  if (!file) {
    throw new Error('Please choose a document file to upload.');
  }

  if (!ALLOWED_DOCUMENT_MIME_TYPES.includes(file.type)) {
    throw new Error(
      'Unsupported file format. Upload a JPEG, PNG, or PDF document.'
    );
  }

  if (typeof file.size !== 'number' || file.size <= 0) {
    throw new Error('Selected file appears empty. Please choose a valid file.');
  }

  if (file.size > MAX_DOCUMENT_SIZE_BYTES) {
    throw new Error('File exceeds the 5 MB size limit.');
  }
}

export async function getOnboardingStatus(options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/drivers/onboarding'),
    sampleResolver: (store) => store.onboarding,
  });
}

export async function submitOnboarding(payload, options = {}) {
  const safePayload = {
    governmentIdType: payload?.governmentIdType,
    governmentIdMasked: payload?.governmentIdMasked,
    licenseNumber: payload?.licenseNumber?.trim(),
    licenseExpiryDate: payload?.licenseExpiryDate,
    licenseClass: payload?.licenseClass || 'MCWG',
    declarationAccepted: Boolean(payload?.declarationAccepted),
  };

  if (!safePayload.declarationAccepted) {
    throw new Error('Please confirm the driver compliance declaration before submitting.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.post('/drivers/onboarding', safePayload),
    sampleResolver: (store) => {
      // KYC approval is strictly server/admin-controlled; submission always enters PENDING review.
      store.onboarding = {
        ...store.onboarding,
        ...safePayload,
        kycStatus: KYC_STATUS.PENDING,
        rejectionReason: null,
        submittedAt: new Date().toISOString(),
      };
      store.profile = {
        ...store.profile,
        kycStatus: KYC_STATUS.PENDING,
        licenseNumber: safePayload.licenseNumber || store.profile.licenseNumber,
        licenseExpiryDate:
          safePayload.licenseExpiryDate || store.profile.licenseExpiryDate,
      };
      return store.onboarding;
    },
  });
}

export async function uploadDocument(documentType, file, options = {}) {
  if (!documentType) {
    throw new Error('Document type is required.');
  }

  validateOnboardingFile(file);

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      apiClient.post('/drivers/documents/upload-url', {
        documentType,
        fileName: file.name,
        mimeType: file.type,
        sizeBytes: file.size,
      }),
    sampleResolver: (store) => {
      const existing = store.onboarding.documents[documentType] || {
        type: documentType,
        label: documentType,
        required: false,
      };

      const uploadedAt = new Date().toISOString();
      const safeFileName = file.name.replace(/[^a-zA-Z0-9._-]/g, '_');

      // Honest upload metadata only — never mark uploaded documents as APPROVED client-side.
      const updatedDoc = {
        ...existing,
        type: documentType,
        fileName: file.name,
        mimeType: file.type,
        sizeBytes: file.size,
        storagePath: `driver-kyc/${store.profile.id}/${documentType}-${safeFileName}`,
        uploadedAt,
        status: KYC_STATUS.PENDING,
        rejectionReason: null,
      };

      store.onboarding.documents[documentType] = updatedDoc;
      return updatedDoc;
    },
  });
}
