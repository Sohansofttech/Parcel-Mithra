import apiClient from '@/services/api/apiClient';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';
import { isLocalCustomerPreviewSession } from '@/utils/customerPreview';

export function loadRazorpayScript() {
  if (typeof window === 'undefined') return Promise.resolve(false);
  if (window.Razorpay) return Promise.resolve(true);

  return new Promise((resolve) => {
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.async = true;
    script.onload = () => resolve(true);
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
}

const PREVIEW_PAYMENTS_KEY = 'pm_demo_customer_payments_v1';

const SEED_PREVIEW_PAYMENTS = [
  {
    paymentId: 'demo-pay-1001',
    bookingId: 'demo-bk-1001',
    bookingNumber: 'PM-2026-1001',
    amountInr: 104.37,
    currency: 'INR',
    status: 'DEMO_SIMULATED',
    method: 'UPI (DEMO)',
    isDemo: true,
    createdAt: new Date(Date.now() - 40 * 60 * 1000).toISOString(),
  },
];

function readPreviewPayments() {
  try {
    const raw = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem(PREVIEW_PAYMENTS_KEY) : null;
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) return parsed;
    }
  } catch {
    // Ignore storage errors
  }
  return SEED_PREVIEW_PAYMENTS.map((p) => ({ ...p }));
}

function writePreviewPayments(next) {
  try {
    if (typeof sessionStorage !== 'undefined') {
      sessionStorage.setItem(PREVIEW_PAYMENTS_KEY, JSON.stringify(next));
    }
  } catch {
    // Ignore storage errors
  }
}

function normalizePaymentRecord(tx) {
  if (!tx) return tx;
  const resolvedId = tx.id || tx.paymentId;
  const resolvedMethod =
    tx.paymentMethod || tx.method || (tx.razorpayOrderId ? 'RAZORPAY' : 'CASH_ON_DELIVERY');
  return {
    ...tx,
    id: resolvedId,
    paymentId: resolvedId,
    paymentMethod: resolvedMethod,
    method: resolvedMethod,
  };
}

export const customerPaymentService = {
  async listTransactions() {
    if (await isLocalCustomerPreviewSession()) {
      return {
        data: readPreviewPayments().map(normalizePaymentRecord),
        isDemo: true,
        isPreview: true,
      };
    }
    const { data } = await apiClient.get('/payments/my');
    const items = Array.isArray(data?.data) ? data.data : Array.isArray(data) ? data : [];
    return { data: items.map(normalizePaymentRecord), isDemo: false };
  },

  async recordDemoPreviewPayment({ bookingId, bookingNumber, amountInr }) {
    if (!(await isLocalCustomerPreviewSession())) {
      throw new Error('Demo payment simulation is only available in local preview mode.');
    }
    const entry = {
      paymentId: `demo-pay-${Date.now()}`,
      bookingId,
      bookingNumber,
      amountInr: Number(amountInr || 0),
      currency: 'INR',
      status: 'DEMO_SIMULATED',
      method: 'DEMO_PREVIEW',
      isDemo: true,
      createdAt: new Date().toISOString(),
    };
    const existing = readPreviewPayments();
    writePreviewPayments([entry, ...existing]);
    return entry;
  },

  async createOrder({ bookingId, idempotencyKey }) {
    const { data } = await apiClient.post('/payments/orders', {
      bookingId,
      idempotencyKey: idempotencyKey || `pay-${bookingId}`,
    });
    return data?.data ?? data;
  },

  async verifySignature({ bookingId, razorpayOrderId, razorpayPaymentId, razorpaySignature, paymentMethod }) {
    const { data } = await apiClient.post('/payments/verify', {
      bookingId,
      razorpayOrderId,
      razorpayPaymentId,
      razorpaySignature,
      paymentMethod,
    });
    return normalizePaymentRecord(data?.data ?? data);
  },

  async recordCashOnDelivery({ bookingId }) {
    if (await isLocalCustomerPreviewSession()) {
      return normalizePaymentRecord({
        paymentId: `demo-cod-${Date.now()}`,
        bookingId,
        status: 'PENDING',
        paymentMethod: 'CASH_ON_DELIVERY',
        method: 'CASH_ON_DELIVERY',
      });
    }
    const { data } = await apiClient.post('/payments/cod', { bookingId });
    return normalizePaymentRecord(data?.data ?? data);
  },

  async openRazorpayCheckout({ order, customer, onSuccess, onFailure, onDismiss }) {
    if (!integrationsConfig.isRazorpayConfigured) {
      throw new Error(
        'Razorpay is not configured. Set VITE_RAZORPAY_KEY_ID in frontend/web-app/.env.'
      );
    }
    const loaded = await loadRazorpayScript();
    if (!loaded || !window.Razorpay) {
      throw new Error('Unable to load Razorpay Checkout script.');
    }

    const options = {
      key: integrationsConfig.razorpayKeyId,
      amount: order.amountPaise,
      currency: order.currency || 'INR',
      name: 'Parcel-Mithra',
      description: `Delivery Booking ${order.bookingNumber || order.bookingId}`,
      order_id: order.razorpayOrderId,
      prefill: {
        name: customer?.fullName || '',
        email: customer?.email || '',
        contact: customer?.phone || '',
      },
      theme: { color: '#1E6BFF' },
      handler: async (response) => {
        try {
          const verified = await customerPaymentService.verifySignature({
            bookingId: order.bookingId,
            razorpayOrderId: response.razorpay_order_id,
            razorpayPaymentId: response.razorpay_payment_id,
            razorpaySignature: response.razorpay_signature,
          });
          onSuccess?.(verified);
        } catch (err) {
          onFailure?.(err);
        }
      },
      modal: {
        ondismiss: () => onDismiss?.(),
      },
    };

    const rzp = new window.Razorpay(options);
    rzp.on('payment.failed', (resp) => {
      onFailure?.(new Error(resp?.error?.description || 'Payment failed in Razorpay Checkout.'));
    });
    rzp.open();
  },

  downloadReceipt(tx) {
    const lines = [
      'PARCEL-MITHRA — PAYMENT RECEIPT',
      '=======================================',
      `Receipt ID     : ${tx.paymentId}`,
      `Booking Number : ${tx.bookingNumber || tx.bookingId}`,
      `Order ID       : ${tx.razorpayOrderId || 'N/A'}`,
      `Payment ID     : ${tx.razorpayPaymentId || 'N/A'}`,
      `Amount         : INR ${Number(tx.amountInr || 0).toFixed(2)}`,
      `Method         : ${tx.method || 'RAZORPAY'}`,
      `Status         : ${tx.status}`,
      `Timestamp      : ${new Date(tx.paidAt || tx.createdAt).toLocaleString()}`,
      '=======================================',
      'Picked up. Delivered. Simplified.',
    ].join('\n');

    const blob = new Blob([lines], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `parcel-mithra-receipt-${tx.bookingNumber || tx.paymentId}.txt`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
  },
};
