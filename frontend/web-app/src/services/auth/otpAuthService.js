import apiClient from '@/services/api/apiClient';

const STORAGE_KEY = 'parcelMithraOtpSession';

export function readStoredOtpSession() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed?.access_token || !parsed?.user) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function writeStoredOtpSession(session) {
  try {
    if (!session) {
      localStorage.removeItem(STORAGE_KEY);
      return;
    }
    localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
  } catch {
    // ignore storage quota errors
  }
}

export function normalizeOtpSession(apiSession) {
  if (!apiSession?.accessToken) return null;
  return {
    provider: 'mobile_otp',
    access_token: apiSession.accessToken,
    refresh_token: apiSession.refreshToken,
    expires_at: apiSession.expiresAt,
    user: {
      id: apiSession.user.id,
      phone: apiSession.user.phone,
      fullName: apiSession.user.fullName,
      role: apiSession.user.role,
      accountStatus: apiSession.user.accountStatus,
      customerId: apiSession.user.customerId,
      driverId: apiSession.user.driverId,
      driverKycStatus: apiSession.user.driverKycStatus,
      driverAvailability: apiSession.user.driverAvailability,
    },
  };
}

export async function fetchPublicAuthConfig() {
  const { data } = await apiClient.get('/auth/config', { skipAuth: true });
  return data?.data || null;
}

export async function sendMobileOtp({ phone, recaptchaToken, recaptchaAction = 'otp_send' }) {
  const { data } = await apiClient.post(
    '/auth/otp/send',
    { phone, recaptchaToken, recaptchaAction },
    { skipAuth: true }
  );
  return data?.data;
}

export async function verifyMobileOtp({ phone, otp, challengeId, requestedPortal, fullName }) {
  const { data } = await apiClient.post(
    '/auth/otp/verify',
    { phone, otp, challengeId, requestedPortal, fullName },
    { skipAuth: true }
  );
  const normalized = normalizeOtpSession(data?.data);
  writeStoredOtpSession(normalized);
  return normalized;
}

export async function refreshMobileOtpSession() {
  const current = readStoredOtpSession();
  if (!current?.refresh_token) {
    writeStoredOtpSession(null);
    return null;
  }
  try {
    const { data } = await apiClient.post(
      '/auth/refresh',
      { refreshToken: current.refresh_token },
      { skipAuth: true }
    );
    const normalized = normalizeOtpSession(data?.data);
    writeStoredOtpSession(normalized);
    return normalized;
  } catch (err) {
    const status = err?.response?.status;
    // A 403 means the refresh endpoint understood the session but the account or
    // selected portal is not currently authorized. Preserve the credential so the
    // app can show the authorization error and the user can explicitly switch or
    // sign out. Only a rejected refresh credential (401) is stale session state.
    if (status === 401) {
      writeStoredOtpSession(null);
    }
    throw err;
  }
}

export async function logoutMobileOtpSession() {
  try {
    await apiClient.post('/auth/logout');
  } catch {
    // Always clear local session even if backend token already expired
  } finally {
    writeStoredOtpSession(null);
  }
}

export function extractApiError(err, fallback = 'Something went wrong. Please try again.') {
  return (
    err?.response?.data?.errors?.[0]?.message ||
    err?.response?.data?.error?.message ||
    err?.response?.data?.message ||
    err?.message ||
    fallback
  );
}
