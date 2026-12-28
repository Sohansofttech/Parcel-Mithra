import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

let accessTokenGetter = () => null;
let unauthorizedHandler = null;

export function registerAccessTokenGetter(fn) {
  accessTokenGetter = typeof fn === 'function' ? fn : () => null;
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

apiClient.interceptors.request.use((config) => {
  const token = accessTokenGetter();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    const requestUrl = error?.config?.url || '';
    if (status === 401 && unauthorizedHandler && !requestUrl.includes('/auth/me')) {
      unauthorizedHandler();
    }
    return Promise.reject(error);
  }
);

export default apiClient;
