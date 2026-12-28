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

const productionApiConfig = isProductionBuild
  ? getProductionApiConfig(configuredBaseURL)
  : null;
const baseURL = isProductionBuild
  ? productionApiConfig.baseURL
  : configuredBaseURL || 'http://localhost:8080/api/v1';

let accessTokenGetter = () => null;
let tokenRefresher = null;
let inFlightRefresh = null;
let unauthorizedHandler = null;

export function registerAccessTokenGetter(fn) {
  accessTokenGetter = typeof fn === 'function' ? fn : () => null;
}

export function registerTokenRefresher(fn) {
  tokenRefresher = typeof fn === 'function' ? fn : null;
}

export function registerUnauthorizedHandler(fn) {
  unauthorizedHandler = typeof fn === 'function' ? fn : null;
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

  if (!config.skipAuth) {
    const token = await accessTokenGetter();
    if (token) {
      // Axios v1 uses AxiosHeaders; set preserves the other configured headers.
      config.headers.set('Authorization', `Bearer ${token}`);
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
    const hadToken = Boolean(originalRequest?.headers?.Authorization);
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
          originalRequest.headers.Authorization = `Bearer ${nextToken}`;
          return apiClient(originalRequest);
        }
      } catch (_refreshError) {
        if (unauthorizedHandler && !requestUrl.includes('/auth/me')) {
          unauthorizedHandler();
        }
        return Promise.reject(error);
      }
    }

    if (status === 401 && unauthorizedHandler && !requestUrl.includes('/auth/me')) {
      unauthorizedHandler();
    }

    return Promise.reject(error);
  }
);

export default apiClient;
