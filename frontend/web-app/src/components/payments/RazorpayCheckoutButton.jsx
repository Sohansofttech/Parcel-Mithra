import { useState } from 'react';
import { CreditCard } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { useToast } from '@/components/feedback/ToastProvider';
import { createPaymentOrder, verifyPayment } from '@/services/api/paymentApi';
import { extractApiError } from '@/services/auth/otpAuthService';

function loadRazorpayScript() {
  return new Promise((resolve) => {
    if (window.Razorpay) {
      resolve(true);
      return;
    }
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.async = true;
    script.onload = () => resolve(true);
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
}

export function RazorpayCheckoutButton({ bookingId, amountInr, bookingNumber, onVerified, label }) {
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function handlePay() {
    setBusy(true);
    try {
      const loaded = await loadRazorpayScript();
      if (!loaded) {
        toast.push('Unable to load Razorpay Checkout. Check network connection.', 'error');
        setBusy(false);
        return;
      }

      const order = await createPaymentOrder(bookingId);
      const rzp = new window.Razorpay({
        key: order.razorpayKeyId,
        amount: order.amountPaise,
        currency: order.currency,
        name: 'PARCEL MITHRA',
        description: `Two-wheeler delivery ${bookingNumber || ''} (${order.mode.toUpperCase()} MODE)`,
        order_id: order.razorpayOrderId,
        theme: { color: '#0B1F4B' },
        handler: async (response) => {
          try {
            const verified = await verifyPayment({
              razorpayOrderId: response.razorpay_order_id,
              razorpayPaymentId: response.razorpay_payment_id,
              razorpaySignature: response.razorpay_signature,
            });
            toast.push('Payment verified successfully.', 'success');
            onVerified?.(verified);
          } catch (err) {
            toast.push(extractApiError(err, 'Payment signature verification failed.'), 'error');
          } finally {
            setBusy(false);
          }
        },
        modal: {
          ondismiss: () => {
            toast.push('Payment cancelled before completion.', 'info');
            setBusy(false);
          },
        },
      });
      rzp.on('payment.failed', (resp) => {
        toast.push(resp?.error?.description || 'Payment failed.', 'error');
        setBusy(false);
      });
      rzp.open();
    } catch (err) {
      toast.push(extractApiError(err, 'Unable to start Razorpay checkout.'), 'error');
      setBusy(false);
    }
  }

  return (
    <Button size="sm" onClick={handlePay} disabled={busy}>
      <CreditCard className="h-4 w-4" />
      {busy ? 'Opening Razorpay…' : label || `Pay ₹${amountInr} (Test)`}
    </Button>
  );
}
