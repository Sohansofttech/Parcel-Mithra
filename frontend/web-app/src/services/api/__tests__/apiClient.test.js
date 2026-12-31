import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient, {
  registerAccessTokenGetter,
  registerTokenRefresher,
  registerUnauthorizedHandler,
} from '@/services/api/apiClient';

function responseError(config, status) {
  const error = new Error(`HTTP ${status}`);
  error.config = config;
  error.response = { status, data: { message: `HTTP ${status}` }, config };
  return error;
}

describe('apiClient session failure handling', () => {
  afterEach(() => {
    registerAccessTokenGetter(() => null);
    registerTokenRefresher(null);
    registerUnauthorizedHandler(null);
  });

  it('retrieves and attaches the current bearer token to every protected request', async () => {
    const getToken = vi.fn(async () => 'test-token-never-logged');
    const authorizationHeaders = [];
    registerAccessTokenGetter(getToken);
    const adapter = async (config) => {
      authorizationHeaders.push(config.headers.get('Authorization'));
      return {
        config,
        data: { success: true, data: [] },
        status: 200,
        statusText: 'OK',
        headers: {},
      };
    };

    await apiClient.get('/admin/dashboard/overview', { adapter });
    await apiClient.get('/admin/live-tracking', { adapter });

    expect(getToken).toHaveBeenCalledTimes(2);
    expect(authorizationHeaders).toEqual([
      'Bearer test-token-never-logged',
      'Bearer test-token-never-logged',
    ]);
  });

  it('removes a stale bearer token from public OTP requests', async () => {
    const getToken = vi.fn(async () => 'current-session-token');
    const authorizationHeaders = [];
    registerAccessTokenGetter(getToken);
    const adapter = async (config) => {
      authorizationHeaders.push(config.headers.get('Authorization'));
      return {
        config,
        data: { success: true, data: { challengeId: 'challenge-1' } },
        status: 200,
        statusText: 'OK',
        headers: {},
      };
    };

    await apiClient.post('/auth/otp/send', { phone: '9876543210' }, {
      skipAuth: true,
      headers: { Authorization: 'Bearer stale-session-token' },
      adapter,
    });

    expect(getToken).not.toHaveBeenCalled();
    expect(authorizationHeaders).toEqual([undefined]);
  });

  it('keeps the session when a protected request 401 is followed by a transient refresh failure', async () => {
    const onUnauthorized = vi.fn();
    registerAccessTokenGetter(async () => 'valid-looking-access-token');
    registerTokenRefresher(async () => {
      const error = new Error('backend temporarily unavailable');
      error.response = { status: 503 };
      throw error;
    });
    registerUnauthorizedHandler(onUnauthorized);

    await expect(apiClient.get('/admin/dashboard', {
      adapter: async (config) => { throw responseError(config, 401); },
    })).rejects.toMatchObject({ response: { status: 401 } });

    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('clears the session only when refresh rejects the credential with 401', async () => {
    const onUnauthorized = vi.fn();
    registerAccessTokenGetter(async () => 'expired-access-token');
    registerTokenRefresher(async () => {
      const error = new Error('refresh credential expired');
      error.response = { status: 401 };
      throw error;
    });
    registerUnauthorizedHandler(onUnauthorized);

    await expect(apiClient.get('/admin/dashboard', {
      adapter: async (config) => { throw responseError(config, 401); },
    })).rejects.toMatchObject({ response: { status: 401 } });

    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    expect(onUnauthorized.mock.calls[0][0]).toMatchObject({ response: { status: 401 } });
  });

  it('keeps the session when a refreshed token is rejected by one resource endpoint', async () => {
    const onUnauthorized = vi.fn();
    const refresh = vi.fn(async () => ({ access_token: 'refreshed-access-token' }));
    let attempts = 0;
    registerAccessTokenGetter(async () => 'expired-access-token');
    registerTokenRefresher(refresh);
    registerUnauthorizedHandler(onUnauthorized);

    await expect(apiClient.get('/admin/dashboard/overview', {
      adapter: async (config) => {
        attempts += 1;
        throw responseError(config, 401);
      },
    })).rejects.toMatchObject({ response: { status: 401 } });

    expect(attempts).toBe(2);
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('does not clear a session for a protected endpoint 403', async () => {
    const onUnauthorized = vi.fn();
    registerAccessTokenGetter(async () => 'access-token');
    registerTokenRefresher(vi.fn());
    registerUnauthorizedHandler(onUnauthorized);

    await expect(apiClient.get('/admin/dashboard', {
      adapter: async (config) => { throw responseError(config, 403); },
    })).rejects.toMatchObject({ response: { status: 403 } });

    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('does not clear a stored session when a 401 request had no bearer header', async () => {
    const onUnauthorized = vi.fn();
    registerAccessTokenGetter(async () => null);
    registerTokenRefresher(null);
    registerUnauthorizedHandler(onUnauthorized);

    await expect(apiClient.get('/admin/dashboard', {
      adapter: async (config) => { throw responseError(config, 401); },
    })).rejects.toMatchObject({ response: { status: 401 } });

    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('retries with the newly refreshed token and keeps refresh single-flight for concurrent 401s', async () => {
    let currentToken = 'expired-token';
    const refresh = vi.fn(async () => {
      await new Promise((resolve) => setTimeout(resolve, 20));
      currentToken = 'fresh-rotated-token';
      return { access_token: currentToken };
    });
    const seenHeaders = [];
    registerAccessTokenGetter(async () => currentToken);
    registerTokenRefresher(refresh);

    const adapter = async (config) => {
      const authHeader = config.headers.get('Authorization');
      seenHeaders.push({ url: config.url, authHeader });
      if (authHeader === 'Bearer expired-token') {
        throw responseError(config, 401);
      }
      return {
        config,
        data: { success: true, data: { ok: true } },
        status: 200,
        statusText: 'OK',
        headers: {},
      };
    };

    const [r1, r2] = await Promise.all([
      apiClient.get('/admin/dashboard/overview', { adapter }),
      apiClient.get('/admin/live-tracking', { adapter }),
    ]);

    expect(r1.status).toBe(200);
    expect(r2.status).toBe(200);
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(seenHeaders.filter((h) => h.authHeader === 'Bearer fresh-rotated-token')).toHaveLength(2);
  });
});
