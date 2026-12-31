import { IS_DEV_DIRECT_PORTAL_MODE } from '@/constants/appConstants';

export function formatErrorMessage(error) {
  if (!error) return 'An unexpected error occurred.';
  if (typeof error === 'string') return error;
  if (error.code === 'API_BASE_URL_INVALID') {
    return error.message;
  }
  if (error.response?.status === 401 && IS_DEV_DIRECT_PORTAL_MODE) {
    return 'Protected backend data is unavailable in unauthenticated local development mode.';
  }
  const apiMessage = error.response?.data?.message;
  const reqPath = error.config?.url || '';
  if (error.response?.status === 404) {
    return apiMessage
      ? `${apiMessage}${reqPath ? ` (${reqPath})` : ''} — confirm the latest Spring Boot backend is running.`
      : `Endpoint not found${reqPath ? ` (${reqPath})` : ''}. Confirm the latest Spring Boot backend is running.`;
  }
  if (error.response?.status === 405) {
    return apiMessage || `HTTP method not allowed${reqPath ? ` (${reqPath})` : ''}.`;
  }
  if (apiMessage) return apiMessage;
  if (error.response?.status === 401) {
    return 'Authentication required. Please sign in with a valid account.';
  }
  if (error.response?.status === 403) {
    return 'Access denied. Your account role does not have permission for this action.';
  }
  if (error.response?.status === 503) {
    return 'Service temporarily unavailable. Confirm Supabase PostgreSQL is connected.';
  }
  if (error.message === 'Network Error') {
    return 'Unable to reach the PARCEL MITHRA API server. Confirm the backend is running.';
  }
  return error.message || 'An unexpected error occurred.';
}

export function formatCurrencyINR(amount) {
  if (amount === null || amount === undefined || (typeof amount === 'string' && amount.trim() === '') || Number.isNaN(Number(amount))) return '—';
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(amount));
}

export function formatDateTime(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date);
}

export function formatNumber(value) {
  if (value === null || value === undefined || (typeof value === 'string' && value.trim() === '') || Number.isNaN(Number(value))) return '—';
  return new Intl.NumberFormat('en-IN').format(Number(value));
}

export function cn(...classes) {
  return classes.filter(Boolean).join(' ');
}
