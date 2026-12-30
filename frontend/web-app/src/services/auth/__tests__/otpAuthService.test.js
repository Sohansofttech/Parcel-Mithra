import { beforeEach, describe, expect, it, vi } from 'vitest';

const { mockPost } = vi.hoisted(() => ({ mockPost: vi.fn() }));

vi.mock('@/services/api/apiClient', () => ({
  default: { post: mockPost },
}));

import {
  logoutMobileOtpSession,
  readStoredOtpSession,
  refreshMobileOtpSession,
  sendMobileOtp,
  verifyMobileOtp,
  writeStoredOtpSession,
} from '@/services/auth/otpAuthService';

describe('sendMobileOtp reCAPTCHA transport', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    writeStoredOtpSession(null);
    mockPost.mockResolvedValue({ data: { data: { challengeId: 'test-challenge' } } });
  });

  it('passes the exact fresh token under recaptchaToken without transforming it', async () => {
    const token = 'opaque+token/with=chars';

    await sendMobileOtp({
      phone: '9876543210',
      recaptchaToken: token,
      recaptchaAction: 'otp_send',
    });

    expect(mockPost).toHaveBeenCalledTimes(1);
    expect(mockPost).toHaveBeenCalledWith(
      '/auth/otp/send',
      {
        phone: '9876543210',
        recaptchaToken: token,
        recaptchaAction: 'otp_send',
      },
      { skipAuth: true }
    );
  });

  it('sends the selected portal with OTP verification', async () => {
    mockPost.mockResolvedValue({
      data: {
        data: {
          accessToken: 'test-access-token',
          refreshToken: 'test-refresh-token',
          expiresAt: '2030-01-01T00:00:00Z',
          user: { id: 'user-1', role: 'DRIVER' },
        },
      },
    });

    await verifyMobileOtp({
      phone: '8884176048',
      otp: '123456',
      challengeId: 'challenge-1',
      requestedPortal: 'DRIVER',
    });

    expect(mockPost).toHaveBeenCalledWith(
      '/auth/otp/verify',
      {
        phone: '8884176048',
        otp: '123456',
        challengeId: 'challenge-1',
        requestedPortal: 'DRIVER',
        fullName: undefined,
      },
      { skipAuth: true }
    );
    expect(readStoredOtpSession()?.user.role).toBe('DRIVER');
  });

  it('keeps the server role through refresh, logout, and a later portal login', async () => {
    const sessionResponse = (role, accessToken) => ({
      data: {
        data: {
          accessToken,
          refreshToken: `${accessToken}-refresh`,
          expiresAt: '2030-01-01T00:00:00Z',
          user: { id: 'user-1', role },
        },
      },
    });

    mockPost.mockResolvedValueOnce(sessionResponse('DRIVER', 'driver-token'));
    await verifyMobileOtp({ phone: '8884176048', otp: '123456', requestedPortal: 'DRIVER' });
    expect(readStoredOtpSession()?.user.role).toBe('DRIVER');

    mockPost.mockResolvedValueOnce(sessionResponse('DRIVER', 'driver-token-refreshed'));
    await refreshMobileOtpSession();
    expect(readStoredOtpSession()?.user.role).toBe('DRIVER');

    await logoutMobileOtpSession();
    expect(readStoredOtpSession()).toBeNull();

    mockPost.mockResolvedValueOnce(sessionResponse('CUSTOMER', 'customer-token'));
    await verifyMobileOtp({ phone: '8884176048', otp: '654321', requestedPortal: 'CUSTOMER' });
    expect(readStoredOtpSession()?.user.role).toBe('CUSTOMER');
  });

  it('preserves a session when refresh is denied for authorization rather than invalid credentials', async () => {
    writeStoredOtpSession({
      provider: 'mobile_otp',
      access_token: 'admin-access-token',
      refresh_token: 'admin-refresh-token',
      user: { id: 'user-1', role: 'SUPER_ADMIN' },
    });
    mockPost.mockRejectedValueOnce({ response: { status: 403 } });

    await expect(refreshMobileOtpSession()).rejects.toMatchObject({ response: { status: 403 } });
    expect(readStoredOtpSession()?.user.role).toBe('SUPER_ADMIN');
  });

  it('clears a session when the backend rejects its refresh credential', async () => {
    writeStoredOtpSession({
      provider: 'mobile_otp',
      access_token: 'expired-access-token',
      refresh_token: 'revoked-refresh-token',
      user: { id: 'user-1', role: 'SUPER_ADMIN' },
    });
    mockPost.mockRejectedValueOnce({ response: { status: 401 } });

    await expect(refreshMobileOtpSession()).rejects.toMatchObject({ response: { status: 401 } });
    expect(readStoredOtpSession()).toBeNull();
  });
});
