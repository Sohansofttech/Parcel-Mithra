export function formatErrorMessage(error) {
  if (!error) return 'An unexpected error occurred.';
  if (typeof error === 'string') return error;
  const apiMessage = error.response?.data?.message;
  if (apiMessage) return apiMessage;
  if (error.message === 'Network Error') {
    return 'Unable to reach the PARCEL MITHRA API server. Confirm the backend is running.';
  }
  return error.message || 'An unexpected error occurred.';
}

export function cn(...classes) {
  return classes.filter(Boolean).join(' ');
}
