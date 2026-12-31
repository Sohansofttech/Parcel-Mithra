import apiClient from '@/services/api/apiClient';

/**
 * Razorpay TEST-mode payment REST helpers backed by Java Spring Boot.
 * Secret keys and HMAC verification live exclusively on the server.
 */
export async function createPaymentOrder(bookingId) {
  const { data } = await apiClient.post('/payments/orders', { bookingId });
  return data?.data;
}

export async function verifyPayment({ razorpayOrderId, razorpayPaymentId, razorpaySignature }) {
  const { data } = await apiClient.post('/payments/verify', {
    razorpayOrderId,
    razorpayPaymentId,
    razorpaySignature,
  });
  return data?.data;
}

export async function listMyPayments(signal) {
  const { data } = await apiClient.get('/payments/my', { signal });
  return data?.data || [];
}

export async function processAdminRazorpayRefund(paymentId, { amountInr, reason }) {
  const { data } = await apiClient.post(`/payments/admin/${paymentId}/razorpay-refund`, {
    amountInr,
    reason,
  });
  return data?.data;
}
