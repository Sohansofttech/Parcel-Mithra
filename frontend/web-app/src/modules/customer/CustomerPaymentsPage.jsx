import { useCallback, useEffect, useState } from 'react';
import { AlertCircle, CheckCircle2, CreditCard, Download, RefreshCw, ShieldCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { RazorpayCheckoutButton } from '@/components/payments/RazorpayCheckoutButton';
import { PaymentReceiptModal } from '@/modules/customer/components/PaymentReceiptModal';
import { useOptionalCustomerPortal } from '@/modules/customer/context/CustomerPortalContext';
import { customerPaymentService } from '@/services/customer/customerPaymentService';
import { NOTIFICATION_EVENTS } from '@/services/customer/customerNotificationService';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';
import { listMyPayments } from '@/services/api/paymentApi';
import { customerService } from '@/services/api/customerService';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';

function statusTone(status) {
  if (status === 'CAPTURED' || status === 'VERIFIED') return 'success';
  if (status === 'FAILED') return 'danger';
  return 'info';
}

function PortalCustomerPayments({ portal }) {
  const { profile, bookings, transactions, isLocalPreview, loading, paymentsError, refreshAll, addNotification } =
    portal;
  const [payingId, setPayingId] = useState(null);
  const [selectedReceiptTx, setSelectedReceiptTx] = useState(null);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  if (loading) return <LoadingState label="Loading payments and receipts…" />;

  const settledOrCodBookingIds = new Set(
    transactions
      .filter(
        (t) =>
          t.status === 'CAPTURED' ||
          t.status === 'VERIFIED' ||
          t.paymentMethod === 'CASH_ON_DELIVERY' ||
          t.method === 'CASH_ON_DELIVERY' ||
          (isLocalPreview && t.status === 'DEMO_SIMULATED')
      )
      .map((t) => t.bookingId)
  );
  const pendingBookings = bookings.filter(
    (b) => !settledOrCodBookingIds.has(b.bookingId) && !String(b.status).startsWith('CANCELLED') && b.status !== 'EXPIRED'
  );

  const handlePayBooking = async (booking) => {
    setPayingId(booking.bookingId);
    setError('');
    setSuccessMsg('');
    try {
      if (isLocalPreview) {
        await customerPaymentService.recordDemoPreviewPayment({
          bookingId: booking.bookingId,
          bookingNumber: booking.bookingNumber,
          amountInr: booking.quotedAmountInr,
        });
        setSuccessMsg(
          `Simulated demo payment recorded for ${booking.bookingNumber} (LOCAL PREVIEW only, not a real Razorpay transaction).`
        );
        setPayingId(null);
        await refreshAll();
        return;
      }
      const order = await customerPaymentService.createOrder({
        bookingId: booking.bookingId,
      });
      await customerPaymentService.openRazorpayCheckout({
        order: { ...order, bookingNumber: booking.bookingNumber },
        customer: profile,
        onSuccess: async () => {
          setSuccessMsg(`Payment verified for booking ${booking.bookingNumber}.`);
          addNotification({
            eventType: NOTIFICATION_EVENTS.PAYMENT_SUCCESS,
            category: 'PAYMENT',
            bookingId: booking.bookingId,
            bookingNumber: booking.bookingNumber,
            title: 'Payment successful',
            description: `Payment verified for ${booking.bookingNumber}.`,
          });
          setPayingId(null);
          await refreshAll();
        },
        onFailure: (err) => {
          const msg = err?.response?.data?.message || err.message || 'Payment verification failed.';
          setError(msg);
          addNotification({
            eventType: NOTIFICATION_EVENTS.PAYMENT_FAILED,
            category: 'PAYMENT',
            bookingId: booking.bookingId,
            bookingNumber: booking.bookingNumber,
            title: 'Payment failed',
            description: msg,
          });
          setPayingId(null);
        },
        onDismiss: () => {
          setPayingId(null);
        },
      });
    } catch (err) {
      setError(err?.response?.data?.message || err.message || 'Unable to initiate Razorpay payment.');
      setPayingId(null);
    }
  };

  return (
    <div className="space-y-6">
      {!integrationsConfig.isRazorpayConfigured && (
        <div className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 p-4 text-xs text-amber-900">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
          <div>
            <p className="font-semibold">Razorpay Checkout key not configured</p>
            <p className="mt-0.5">
              Set <code className="rounded bg-white px-1 font-mono">VITE_RAZORPAY_KEY_ID</code> in{' '}
              <code className="rounded bg-white px-1 font-mono">frontend/web-app/.env</code> and{' '}
              <code className="rounded bg-white px-1 font-mono">RAZORPAY_KEY_ID</code> /{' '}
              <code className="rounded bg-white px-1 font-mono">RAZORPAY_KEY_SECRET</code> in backend{' '}
              <code className="rounded bg-white px-1 font-mono">.env</code> to open Razorpay Test Checkout.
            </p>
          </div>
        </div>
      )}

      {successMsg && (
        <div role="status" className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
          <span>{successMsg}</span>
        </div>
      )}

      {(error || paymentsError) && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error || paymentsError}
        </div>
      )}

      {pendingBookings.length > 0 && (
        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">Pending Booking Payments</h3>
          <div className="mt-3 space-y-3">
            {pendingBookings.map((b) => (
              <div
                key={b.bookingId}
                className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-slate-50/50 p-4"
              >
                <div>
                  <p className="font-mono text-xs font-bold text-slate-900">{b.bookingNumber}</p>
                  <p className="mt-0.5 text-xs text-slate-600">
                    Amount due: <strong className="text-slate-900">INR {Number(b.quotedAmountInr || 0).toFixed(2)}</strong>
                  </p>
                </div>
                <Button
                  size="sm"
                  disabled={(!isLocalPreview && !integrationsConfig.isRazorpayConfigured) || payingId === b.bookingId}
                  onClick={() => handlePayBooking(b)}
                >
                  <ShieldCheck className="h-4 w-4" />
                  {payingId === b.bookingId
                    ? 'Processing…'
                    : isLocalPreview
                    ? 'Simulate Demo Payment (Preview)'
                    : 'Pay with Razorpay'}
                </Button>
              </div>
            ))}
          </div>
        </section>
      )}

      <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5">
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
              <CreditCard className="h-4 w-4" />
            </span>
            <h3 className="font-display text-base font-bold text-slate-900">Transaction History &amp; Receipts</h3>
          </div>
          <Button size="sm" variant="outline" onClick={refreshAll}>
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        </div>

        {transactions.length === 0 ? (
          <p className="mt-4 text-xs text-slate-500">No payment transactions recorded yet.</p>
        ) : (
          <div className="mt-4 space-y-3">
            {transactions.map((tx) => {
              const txKey = tx.id || tx.paymentId;
              const methodLabel = tx.paymentMethod || tx.method || 'RAZORPAY';
              return (
                <div
                  key={txKey}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 transition hover:border-brand-200 hover:shadow-sm"
                >
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="rounded-md bg-slate-100 px-2 py-0.5 font-mono text-xs font-bold text-slate-900">
                        {tx.bookingNumber || tx.bookingId}
                      </span>
                      <StatusBadge tone={statusTone(tx.status)}>
                        {methodLabel === 'CASH_ON_DELIVERY' && tx.status === 'PENDING'
                          ? 'COD (Pay at Delivery)'
                          : tx.status}
                      </StatusBadge>
                    </div>
                    <p className="mt-1.5 text-xs text-slate-500">
                      {methodLabel} · {new Date(tx.paidAt || tx.createdAt).toLocaleString()}
                    </p>
                  </div>
                  <div className="flex items-center gap-3">
                    <span className="font-display text-sm font-bold text-slate-900 tabular-nums">
                      INR {Number(tx.amountInr || 0).toFixed(2)}
                    </span>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => setSelectedReceiptTx(tx)}
                    >
                      <Download className="h-3.5 w-3.5" />
                      Receipt
                    </Button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>

      {selectedReceiptTx && (
        <PaymentReceiptModal
          transaction={selectedReceiptTx}
          booking={bookings.find((b) => b.bookingId === selectedReceiptTx.bookingId) || null}
          customer={profile}
          onClose={() => setSelectedReceiptTx(null)}
        />
      )}
    </div>
  );
}

function StandaloneCustomerPayments() {
  const [payments, setPayments] = useState([]);
  const [allBookings, setAllBookings] = useState([]);
  const [pendingBookings, setPendingBookings] = useState([]);
  const [selectedReceiptTx, setSelectedReceiptTx] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const [payList, bookingRes] = await Promise.all([
        listMyPayments(signal),
        customerService.getBookings({ page: 0, size: 50 }),
      ]);
      const safePayments = Array.isArray(payList) ? payList : [];
      setPayments(safePayments);

      const bookingItems = Array.isArray(bookingRes?.data?.items)
        ? bookingRes.data.items
        : Array.isArray(bookingRes?.items)
          ? bookingRes.items
          : [];
      setAllBookings(bookingItems);
      const settledOrCodBookingIds = new Set(
        safePayments
          .filter(
            (p) =>
              p.status === 'CAPTURED' ||
              p.paymentMethod === 'CASH_ON_DELIVERY' ||
              p.method === 'CASH_ON_DELIVERY'
          )
          .map((p) => p.bookingId)
      );
      const unpaid = bookingItems.filter((b) => {
        const bookingId = b.bookingId || b.id;
        const amount = Number(b.finalAmountInr ?? b.quotedAmountInr ?? b.fareBreakdown?.totalInr ?? 0);
        const st = String(b.status || '');
        const isOpen = st !== 'COMPLETED' && !st.startsWith('CANCELLED') && st !== 'EXPIRED';
        return Boolean(bookingId) && isOpen && amount > 0 && !settledOrCodBookingIds.has(bookingId);
      });
      setPendingBookings(unpaid);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const toneForStatus = (status, verified) => {
    if (status === 'CAPTURED' && verified) return 'success';
    if (status === 'FAILED') return 'danger';
    if (status === 'REFUNDED' || status === 'PARTIALLY_REFUNDED') return 'info';
    return 'warning';
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h2 className="font-display text-2xl font-bold text-[#0B1F4B]">Payments &amp; Invoices</h2>
          <p className="mt-1 text-sm text-slate-600">
            Secure Razorpay <strong>TEST mode</strong> checkout with backend HMAC signature verification.
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </Button>
      </div>

      <div className="flex items-start gap-2.5 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-xs text-[#0B1F4B]">
        <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-[#1E6BFF]" />
        <p>
          <strong>TEST MODE ONLY:</strong> Payments are verified server-side by Java Spring Boot using
          Razorpay HMAC-SHA256 signatures before a booking advances. Secret keys are never exposed to the browser.
        </p>
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {loading && <LoadingState label="Loading your payments…" />}

      {!loading && pendingBookings.length > 0 && (
        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <h3 className="mb-3 font-display text-sm font-bold text-[#0B1F4B]">Pending Booking Payments</h3>
          <div className="space-y-2.5">
            {pendingBookings.map((b) => {
              const bookingId = b.bookingId || b.id;
              const amount = b.finalAmountInr ?? b.quotedAmountInr ?? b.fareBreakdown?.totalInr;
              return (
                <div key={bookingId} className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50 px-4 py-3 text-sm">
                  <div>
                    <p className="font-semibold text-[#0B1F4B]">{b.bookingNumber}</p>
                    <p className="text-xs text-slate-500">Status: {b.status} · Amount: {formatCurrencyINR(amount)}</p>
                  </div>
                  <RazorpayCheckoutButton
                    bookingId={bookingId}
                    bookingNumber={b.bookingNumber}
                    amountInr={amount}
                    onVerified={() => load()}
                  />
                </div>
              );
            })}
          </div>
        </section>
      )}

      {!loading && !error && payments.length === 0 && pendingBookings.length === 0 && (
        <EmptyState
          icon={CreditCard}
          title="No payment transactions yet"
          description="Create a two-wheeler delivery booking to pay securely with Razorpay Test Checkout."
        />
      )}

      {!loading && payments.length > 0 && (
        <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Booking #</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Razorpay Order</th>
                  <th className="px-4 py-3">Verification</th>
                  <th className="px-4 py-3">Date</th>
                  <th className="px-4 py-3">Receipt</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {payments.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{p.bookingNumber}</td>
                    <td className="px-4 py-3 font-semibold tabular-nums">{formatCurrencyINR(p.amountInr)}</td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={toneForStatus(p.status, p.signatureVerified)}>{p.status}</StatusBadge>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600">
                      {p.paymentMethod === 'CASH_ON_DELIVERY'
                        ? 'Cash on Delivery'
                        : p.razorpayOrderId || '—'}
                    </td>
                    <td className="px-4 py-3 text-xs">
                      {p.signatureVerified ? (
                        <span className="font-medium text-emerald-700">Verified</span>
                      ) : (
                        <span className="text-amber-700">Pending</span>
                      )}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(p.paidAt || p.createdAt)}</td>
                    <td className="px-4 py-3">
                      <Button size="sm" variant="outline" onClick={() => setSelectedReceiptTx(p)}>
                        <Download className="h-3.5 w-3.5" />
                        Receipt
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {selectedReceiptTx && (
        <PaymentReceiptModal
          transaction={selectedReceiptTx}
          booking={allBookings.find((b) => (b.bookingId || b.id) === selectedReceiptTx.bookingId) || null}
          onClose={() => setSelectedReceiptTx(null)}
        />
      )}
    </div>
  );
}

export function CustomerPaymentsPage() {
  const portal = useOptionalCustomerPortal();
  if (portal) {
    return <PortalCustomerPayments portal={portal} />;
  }
  return <StandaloneCustomerPayments />;
}
