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

export async function getOnboardingStatus() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/onboarding'),
  });
}

export async function submitOnboarding(payload) {
  const safePayload = {
    governmentIdType: payload?.governmentIdType,
    governmentIdMasked: payload?.governmentIdMasked,
    licenseNumber: payload?.licenseNumber?.trim(),
    licenseExpiryDate: payload?.licenseExpiryDate,
    licenseClass: payload?.licenseClass || 'MCWG',
    bankAccountHolder: payload?.bankAccountHolder?.trim(),
    bankName: payload?.bankName?.trim(),
    bankAccountMasked: payload?.bankAccountMasked?.trim(),
    bankIfscCode: payload?.bankIfscCode?.trim()?.toUpperCase(),
    bankUpiId: payload?.bankUpiId?.trim() || '',
    declarationAccepted: Boolean(payload?.declarationAccepted),
  };

  if (!safePayload.declarationAccepted) {
    throw new Error('Please confirm the driver compliance declaration before submitting.');
  }

  return runDriverService({
    liveRequest: () => apiClient.post('/driver/onboarding', safePayload),
  });
}

async function uploadBinaryToSignedUrl(uploadUrl, file) {
  const response = await fetch(uploadUrl, {
    method: 'PUT',
    headers: {
      'Content-Type': file.type,
      'x-upsert': 'true',
    },
    body: file,
  });
  if (!response.ok) {
    throw new Error(`Document upload to storage failed (HTTP ${response.status}).`);
  }
}

export async function uploadDocument(documentType, file) {
  if (!documentType) {
    throw new Error('Document type is required.');
  }

  validateOnboardingFile(file);

  const signedResponse = await runDriverService({
    liveRequest: () =>
      apiClient.post('/driver/documents/upload-url', {
        documentType,
        fileName: file.name,
        mimeType: file.type,
        sizeBytes: file.size,
      }),
  });

  const signed = signedResponse.data;
  if (!signed?.uploadUrl || !signed?.storagePath) {
    throw new Error('Signed upload URL was not returned by the server.');
  }

  await uploadBinaryToSignedUrl(signed.uploadUrl, file);

  return runDriverService({
    liveRequest: () =>
      apiClient.post('/driver/documents/confirm', {
        documentType,
        storagePath: signed.storagePath,
      }),
  });
}
