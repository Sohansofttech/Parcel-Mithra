import apiClient from '@/services/api/apiClient';
import { runDriverService } from './driverServiceHelper';

export async function listJobOffers(params = {}) {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/offers', { params }),
  });
}

export async function getJobDetails(jobId) {
  if (!jobId) {
    throw new Error('Job ID is required.');
  }

  return runDriverService({
    liveRequest: () => apiClient.get(`/driver/offers/${jobId}`),
  });
}

export async function acceptJob(jobId) {
  if (!jobId) {
    throw new Error('Job ID is required.');
  }

  return runDriverService({
    liveRequest: () => apiClient.post(`/driver/offers/${jobId}/accept`),
  });
}

export async function declineJob(jobId, reason = '') {
  if (!jobId) {
    throw new Error('Job ID is required.');
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.post(`/driver/offers/${jobId}/decline`, { reason }),
  });
}

export async function getActiveTrip() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/trips/active'),
  });
}

export async function transitionTripStatus(tripId, nextStatus, metadata = {}) {
  if (!tripId || !nextStatus) {
    throw new Error('Trip ID and next status are required.');
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.post(`/driver/trips/${tripId}/transition`, {
        nextStatus,
        ...metadata,
      }),
  });
}

export async function verifyDeliveryOtp(tripId, otp) {
  if (!tripId) {
    throw new Error('Trip ID is required.');
  }
  if (!/^\d{6}$/.test(String(otp || '').trim())) {
    throw new Error('Enter the 6-digit Delivery Completion OTP from the customer.');
  }
  return runDriverService({
    liveRequest: () => apiClient.post(`/driver/trips/${tripId}/verify-delivery-otp`, { otp: String(otp).trim() }),
  });
}

function dataUrlToPngBlob(dataUrl) {
  const commaIdx = dataUrl.indexOf(',');
  if (commaIdx < 0) {
    throw new Error('Invalid recipient signature image.');
  }
  const base64 = dataUrl.slice(commaIdx + 1);
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return new Blob([bytes], { type: 'image/png' });
}

async function uploadPodArtifact(tripId, artifactType, fileOrBlob, fileName, mimeType) {
  const signedRes = await runDriverService({
    liveRequest: () =>
      apiClient.post(`/driver/trips/${tripId}/pod/upload-url`, {
        artifactType,
        fileName,
        mimeType,
        sizeBytes: fileOrBlob.size,
      }),
  });

  const signed = signedRes.data;
  if (!signed?.uploadUrl || !signed?.storagePath) {
    throw new Error(`Signed upload URL missing for POD ${artifactType.toLowerCase()}.`);
  }

  const uploadRes = await fetch(signed.uploadUrl, {
    method: 'PUT',
    headers: {
      'Content-Type': mimeType,
      'x-upsert': 'true',
    },
    body: fileOrBlob,
  });

  if (!uploadRes.ok) {
    throw new Error(`POD ${artifactType.toLowerCase()} upload failed (HTTP ${uploadRes.status}).`);
  }

  return signed.storagePath;
}

function isStorageNotConfiguredError(err) {
  return (
    err?.response?.status === 503 &&
    Array.isArray(err?.response?.data?.errors) &&
    err.response.data.errors.some((item) => item?.code === 'STORAGE_NOT_CONFIGURED')
  );
}

export async function submitProofOfDelivery(tripId, podPayload) {
  if (!tripId) {
    throw new Error('Trip ID is required.');
  }

  const handoverReference = podPayload?.handoverReference?.trim();
  const recipientName = podPayload?.recipientName?.trim();
  const hasPhoto = Boolean(
    podPayload?.photoFile || podPayload?.photoStoragePath || podPayload?.photoName
  );
  const hasSignature = Boolean(
    podPayload?.signatureDataUrl || podPayload?.signatureStoragePath
  );

  if (!handoverReference && !recipientName) {
    throw new Error('Recipient name or handover reference is required for Proof of Delivery.');
  }

  if (!hasPhoto && !hasSignature) {
    throw new Error('Provide at least a delivery photo or recipient signature.');
  }

  let photoStoragePath = podPayload?.photoStoragePath || null;
  let signatureStoragePath = podPayload?.signatureStoragePath || null;
  let fallbackSignatureDataUrl = null;
  const photoName = podPayload?.photoFile?.name || podPayload?.photoName || null;

  if (podPayload?.photoFile && !photoStoragePath) {
    try {
      photoStoragePath = await uploadPodArtifact(
        tripId,
        'PHOTO',
        podPayload.photoFile,
        podPayload.photoFile.name || 'pod-photo.jpg',
        podPayload.photoFile.type || 'image/jpeg'
      );
    } catch (err) {
      if (!isStorageNotConfiguredError(err)) {
        throw err;
      }
    }
  }

  if (podPayload?.signatureDataUrl && !signatureStoragePath) {
    try {
      const signatureBlob = dataUrlToPngBlob(podPayload.signatureDataUrl);
      signatureStoragePath = await uploadPodArtifact(
        tripId,
        'SIGNATURE',
        signatureBlob,
        'signature.png',
        'image/png'
      );
    } catch (err) {
      if (!isStorageNotConfiguredError(err)) {
        throw err;
      }
      fallbackSignatureDataUrl = podPayload.signatureDataUrl;
    }
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.post(`/driver/trips/${tripId}/pod`, {
        recipientName: recipientName || null,
        handoverReference: handoverReference || null,
        photoName,
        photoStoragePath,
        signatureStoragePath,
        signatureDataUrl: fallbackSignatureDataUrl,
        cashCollectedConfirmed: Boolean(podPayload?.cashCollectedConfirmed),
      }),
  });
}

export async function getTripHistory(params = {}) {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/trips/history', { params }),
  });
}
