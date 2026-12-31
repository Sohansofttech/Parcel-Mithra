import axios from 'axios';

const configuredBaseURL = String(import.meta.env.VITE_API_BASE_URL || '').trim();
const isProductionBuild = import.meta.env.PROD;

function getProductionApiConfig(value) {
  if (!value) {
    return {
      baseURL: undefined,
      error:
        'Production API is not configured. Set VITE_API_BASE_URL to the public HTTPS Spring Boot API base ending in /api/v1, then redeploy.',
    };
  }

  let parsedUrl;
  try {
    parsedUrl = new URL(value);
  } catch {
    return {
      baseURL: undefined,
      error:
        'VITE_API_BASE_URL is invalid for production. Set it to the public HTTPS Spring Boot API base ending in /api/v1.',
    };
  }

  const hostname = parsedUrl.hostname.toLowerCase().replace(/^\[|\]$/g, '');
  const isLoopbackOrPrivateHost =
    hostname === 'localhost' ||
    hostname.endsWith('.localhost') ||
    hostname === '::1' ||
    hostname === '0.0.0.0' ||
    /^127\./.test(hostname) ||
    /^10\./.test(hostname) ||
    /^192\.168\./.test(hostname) ||
    /^169\.254\./.test(hostname) ||
    /^172\.(1[6-9]|2\d|3[01])\./.test(hostname);
  const apiPath = parsedUrl.pathname.replace(/\/+$/, '');

  if (
    parsedUrl.protocol !== 'https:' ||
    isLoopbackOrPrivateHost ||
    !apiPath.endsWith('/api/v1') ||
    parsedUrl.search ||
    parsedUrl.hash ||
    parsedUrl.username ||
    parsedUrl.password
  ) {
    return {
      baseURL: undefined,
      error:
        'VITE_API_BASE_URL must be a public HTTPS Spring Boot API URL. Localhost, private network hosts, and embedded credentials are not allowed in production.',
    };
  }

  return { baseURL: value.replace(/\/+$/, ''), error: null };
}

function normalizeDevBaseUrl(value) {
  const cleaned = String(value || '').trim().replace(/\/+$/, '');
  if (!cleaned) return 'http://localhost:8080/api/v1';
  if (/\/api\/v1\/api\/v1(\/|$)/i.test(cleaned)) {
    return cleaned.replace(/\/api\/v1\/api\/v1/i, '/api/v1');
  }
  return cleaned.endsWith('/api/v1') ? cleaned : `${cleaned}/api/v1`;
}

const productionApiConfig = isProductionBuild
  ? getProductionApiConfig(configuredBaseURL)
  : null;
const baseURL = isProductionBuild
  ? productionApiConfig.baseURL
  : normalizeDevBaseUrl(configuredBaseURL);

let accessTokenGetter = () => null;
let tokenRefresher = null;
let inFlightRefresh = null;
let unauthorizedHandler = null;

/** A failed refresh is only an authentication failure when the backend rejects the
 * refresh credential itself. Network/5xx failures must leave the user's session
 * available so an individual dashboard section can show an error and be retried. */
export function isInvalidRefreshSession(error) {
  return error?.response?.status === 401;
}

export function registerAccessTokenGetter(fn) {
  accessTokenGetter = typeof fn === 'function' ? fn : () => null;
}

export async function getRegisteredAccessToken() {
  try {
    return await accessTokenGetter();
  } catch {
    return null;
  }
}

export function registerTokenRefresher(fn) {
  tokenRefresher = typeof fn === 'function' ? fn : null;
}

export function registerUnauthorizedHandler(fn) {
  unauthorizedHandler = typeof fn === 'function' ? fn : null;
}

/** Single-flight token refresh helper shared by axios retries and SSE reconnects. */
export async function refreshAccessToken() {
  if (!tokenRefresher) return null;
  if (!inFlightRefresh) {
    inFlightRefresh = Promise.resolve(tokenRefresher()).finally(() => {
      inFlightRefresh = null;
    });
  }
  const refreshedSession = await inFlightRefresh;
  return refreshedSession?.access_token || (await accessTokenGetter());
}

function getHeaderValue(headers, name) {
  if (!headers) return undefined;
  if (typeof headers.get === 'function') {
    return headers.get(name);
  }
  const lower = name.toLowerCase();
  const key = Object.keys(headers).find((k) => k.toLowerCase() === lower);
  return key ? headers[key] : undefined;
}

function setHeaderValue(headers, name, value) {
  if (!headers) return;
  if (typeof headers.set === 'function') {
    headers.set(name, value);
    return;
  }
  headers[name] = value;
}

function deleteHeaderValue(headers, name) {
  if (!headers) return;
  if (typeof headers.delete === 'function') {
    headers.delete(name);
    return;
  }
  const lower = name.toLowerCase();
  const key = Object.keys(headers).find((candidate) => candidate.toLowerCase() === lower);
  if (key) delete headers[key];
}

const apiClient = axios.create({
  baseURL,
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

apiClient.interceptors.request.use(async (config) => {
  if (productionApiConfig?.error) {
    const error = new Error(productionApiConfig.error);
    error.code = 'API_BASE_URL_INVALID';
    error.config = config;
    return Promise.reject(error);
  }

  if (config.skipAuth) {
    // Public auth/bootstrap requests must not carry an expired bearer token.
    // Spring's resource-server filter validates any presented token before
    // authorization, including requests to permitAll endpoints.
    deleteHeaderValue(config.headers, 'Authorization');
  }

  const preserveRetryAuthHeader =
    Boolean(config._retry) && Boolean(getHeaderValue(config.headers, 'Authorization'));
  if (!config.skipAuth && !preserveRetryAuthHeader) {
    const token = await accessTokenGetter();
    if (token) {
      // Axios v1 uses AxiosHeaders; set preserves the other configured headers.
      setHeaderValue(config.headers, 'Authorization', `Bearer ${token}`);
    }
  }
  delete config.skipAuth;
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const status = error.response?.status;
    const hadToken = Boolean(getHeaderValue(originalRequest?.headers, 'Authorization'));
    const requestUrl = originalRequest?.url || '';

    if (
      status === 401 &&
      hadToken &&
      tokenRefresher &&
      originalRequest &&
      !originalRequest._retry
    ) {
      originalRequest._retry = true;
      try {
        if (!inFlightRefresh) {
          inFlightRefresh = Promise.resolve(tokenRefresher()).finally(() => {
            inFlightRefresh = null;
          });
        }
        const refreshedSession = await inFlightRefresh;
        const nextToken = refreshedSession?.access_token || (await accessTokenGetter());
        if (nextToken) {
          setHeaderValue(originalRequest.headers, 'Authorization', `Bearer ${nextToken}`);
          return apiClient(originalRequest);
        }
      } catch (refreshError) {
        if (unauthorizedHandler && !requestUrl.includes('/auth/me') && isInvalidRefreshSession(refreshError)) {
          unauthorizedHandler(refreshError);
        }
        return Promise.reject(error);
      }
      if (unauthorizedHandler && !requestUrl.includes('/auth/me')) {
        // A refresh implementation may return null when the persisted refresh
        // credential is absent. That is a genuinely unusable session.
        unauthorizedHandler({ code: 'SESSION_REFRESH_EMPTY', response: { status: 401 } });
      }
      return Promise.reject(error);
    }

    // A 401 response without a bearer header says nothing about the stored
    // session. This can happen during provider/interceptor startup or on a
    // deliberately unauthenticated request; never erase a valid session then.
    // A retried resource request can still be rejected because of an endpoint,
    // role, or backend JWT configuration problem even after the refresh
    // credential was accepted. Let that module surface its own 401; only a
    // refresh request that rejects the refresh credential may terminate the
    // persisted session (handled in the refresh catch above).
    if (
      status === 401 &&
      hadToken &&
      !originalRequest?._retry &&
      unauthorizedHandler &&
      !requestUrl.includes('/auth/me')
    ) {
      unauthorizedHandler(error);
    }

    return Promise.reject(error);
  }
);

export default apiClient;
