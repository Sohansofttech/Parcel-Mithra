import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

let accessTokenGetter = () => null;
let tokenRefresher = null;
let inFlightRefresh = null;

export function registerAccessTokenGetter(fn) {
  accessTokenGetter = typeof fn === 'function' ? fn : () => null;
}

export function registerTokenRefresher(fn) {
  tokenRefresher = typeof fn === 'function' ? fn : null;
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
        return Promise.reject(error);
      }
    }

    return Promise.reject(error);
  }
);

export default apiClient;
