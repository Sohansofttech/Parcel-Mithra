import { useCallback, useEffect, useState } from 'react';
import { CreditCard, RefreshCw, ShieldCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { RazorpayCheckoutButton } from '@/components/payments/RazorpayCheckoutButton';
import { listMyPayments } from '@/services/api/paymentApi';
import { customerService } from '@/services/api/customerService';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';

export function CustomerPaymentsPage() {
  const [payments, setPayments] = useState([]);
  const [pendingBookings, setPendingBookings] = useState([]);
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
      const capturedBookingIds = new Set(
        safePayments.filter((p) => p.status === 'CAPTURED').map((p) => p.bookingId)
      );
      const unpaid = bookingItems.filter((b) => {
        const bookingId = b.bookingId || b.id;
        const amount = Number(b.finalAmountInr ?? b.quotedAmountInr ?? b.fareBreakdown?.totalInr ?? 0);
        const st = String(b.status || '');
        const isOpen = st !== 'COMPLETED' && !st.startsWith('CANCELLED') && st !== 'EXPIRED';
        return Boolean(bookingId) && isOpen && amount > 0 && !capturedBookingIds.has(bookingId);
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
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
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
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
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
                    <td className="px-4 py-3 font-mono text-xs text-slate-600">{p.razorpayOrderId || '—'}</td>
                    <td className="px-4 py-3 text-xs">
                      {p.signatureVerified ? (
                        <span className="font-medium text-emerald-700">Verified</span>
                      ) : (
                        <span className="text-amber-700">Pending</span>
                      )}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(p.paidAt || p.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
