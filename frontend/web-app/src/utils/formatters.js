export function formatErrorMessage(error) {
  if (!error) return 'An unexpected error occurred.';
  if (typeof error === 'string') return error;
  const apiMessage = error.response?.data?.message;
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
  if (amount === null || amount === undefined || Number.isNaN(Number(amount))) return '—';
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
  if (value === null || value === undefined || Number.isNaN(Number(value))) return '—';
  return new Intl.NumberFormat('en-IN').format(Number(value));
}

export function cn(...classes) {
  return classes.filter(Boolean).join(' ');
}
