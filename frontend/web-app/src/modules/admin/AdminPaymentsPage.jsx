import { useCallback, useEffect, useState } from 'react';
import { CreditCard, Download, Eye, RefreshCw, RotateCcw, ShieldCheck, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { processAdminRazorpayRefund } from '@/services/api/paymentApi';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

export function AdminPaymentsPage() {
  const toast = useAdminToast();
  const [tab, setTab] = useState('payments');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [methodFilter, setMethodFilter] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [detail, setDetail] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [refundAmount, setRefundAmount] = useState('');
  const [refundReason, setRefundReason] = useState('');
  const [refundBusy, setRefundBusy] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res =
        tab === 'payments'
          ? await adminApi.getPayments({ search, status: statusFilter, method: methodFilter, page, size: 20 }, signal)
          : await adminApi.getRefunds({ status: statusFilter, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [tab, search, statusFilter, methodFilter, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const openDetail = async (paymentId) => {
    setDetailLoading(true);
    setDetail(null);
    try {
      const res = await adminApi.getPaymentById(paymentId);
      setDetail(res.data);
      setRefundAmount(res.data?.refundableRemainingInr ? String(res.data.refundableRemainingInr) : '');
      setRefundReason('');
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setDetailLoading(false);
    }
  };

  const handleRefund = async (e) => {
    e.preventDefault();
    if (!detail) return;
    setRefundBusy(true);
    try {
      if (detail.payment.razorpayPaymentId && detail.payment.razorpayPaymentId.startsWith('pay_')) {
        await processAdminRazorpayRefund(detail.payment.id, {
          amountInr: Number(refundAmount),
          reason: refundReason.trim(),
        });
        toast.success('Razorpay TEST refund processed and audited.');
      } else {
        await adminApi.initiateRefund(detail.payment.id, {
          amountInr: Number(refundAmount),
          reason: refundReason.trim(),
        });
        toast.success('Refund initiation recorded and audited.');
      }
      openDetail(detail.payment.id);
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setRefundBusy(false);
    }
  };

  const handleExport = async () => {
    try {
      const blob = await adminApi.exportPaymentsCsv({ status: statusFilter, method: methodFilter });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'parcel-mithra-payments.csv';
      a.click();
      URL.revokeObjectURL(url);
      toast.success('Payments CSV exported.');
    } catch (err) {
      toast.error(formatErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Payments & Transactions"
        description="Inspect Razorpay orders, backend HMAC verification status, and authorized refund records."
        actions={
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" size="sm" onClick={handleExport}>
              <Download className="h-3.5 w-3.5" />
              Export CSV
            </Button>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="Payments & Transactions" />

      <div className="flex flex-wrap items-center gap-2">
        <Button variant={tab === 'payments' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('payments'); setStatusFilter(''); setPage(0); }}>
          All Transactions
        </Button>
        <Button variant={tab === 'refunds' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('refunds'); setStatusFilter(''); setPage(0); }}>
          Refund History
        </Button>
      </div>

      <div className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:grid-cols-3">
        {tab === 'payments' && (
          <input
            type="search"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            placeholder="Booking #, Razorpay ID, or customer…"
            className="rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        )}
        <select value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm">
          <option value="">All Statuses</option>
          {tab === 'payments' ? (
            <>
              <option value="CAPTURED">CAPTURED</option>
              <option value="PENDING">PENDING</option>
              <option value="AUTHORIZED">AUTHORIZED</option>
              <option value="FAILED">FAILED</option>
              <option value="REFUNDED">REFUNDED</option>
              <option value="PARTIALLY_REFUNDED">PARTIALLY_REFUNDED</option>
            </>
          ) : (
            <>
              <option value="INITIATED">INITIATED</option>
              <option value="PROCESSED">PROCESSED</option>
              <option value="FAILED">FAILED</option>
            </>
          )}
        </select>
        {tab === 'payments' && (
          <select value={methodFilter} onChange={(e) => { setMethodFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm">
            <option value="">All Methods</option>
            <option value="RAZORPAY_UPI">RAZORPAY_UPI</option>
            <option value="RAZORPAY_CARD">RAZORPAY_CARD</option>
            <option value="RAZORPAY_NETBANKING">RAZORPAY_NETBANKING</option>
            <option value="CASH_ON_DELIVERY">CASH_ON_DELIVERY</option>
            <option value="WALLET">WALLET</option>
          </select>
        )}
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label={`Loading ${tab}…`} />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={CreditCard} title={`No ${tab} found`} description="No matching financial records were returned by the backend." />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Booking #</th>
                  <th className="px-4 py-3">{tab === 'payments' ? 'Customer / Method' : 'Reason'}</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">{tab === 'payments' ? 'Verification' : 'Refund ID'}</th>
                  <th className="px-4 py-3">Created</th>
                  {tab === 'payments' && <th className="px-4 py-3 text-right">Action</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((row) => (
                  <tr key={row.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{row.bookingNumber}</td>
                    <td className="px-4 py-3 text-xs">
                      {tab === 'payments' ? (
                        <>
                          <p className="font-medium text-slate-800">{row.customerName}</p>
                          <p className="text-slate-500">{row.paymentMethod || '—'}</p>
                        </>
                      ) : (
                        <span className="text-slate-700">{row.reason}</span>
                      )}
                    </td>
                    <td className="px-4 py-3 font-semibold tabular-nums">{formatCurrencyINR(row.amountInr)}</td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={row.status === 'CAPTURED' || row.status === 'PROCESSED' ? 'success' : row.status === 'FAILED' ? 'danger' : 'warning'}>
                        {row.status}
                      </StatusBadge>
                    </td>
                    <td className="px-4 py-3 text-xs">
                      {tab === 'payments' ? (
                        <span className={`inline-flex items-center gap-1 font-medium ${row.signatureVerified ? 'text-emerald-700' : 'text-amber-700'}`}>
                          <ShieldCheck className="h-3.5 w-3.5" />
                          {row.signatureVerified ? 'HMAC Verified' : 'Unverified'}
                        </span>
                      ) : (
                        <span className="font-mono text-slate-500">{row.razorpayRefundId || 'Pending'}</span>
                      )}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(row.createdAt)}</td>
                    {tab === 'payments' && (
                      <td className="px-4 py-3 text-right">
                        <Button variant="outline" size="sm" onClick={() => openDetail(row.id)}>
                          <Eye className="h-3.5 w-3.5" />
                          Inspect
                        </Button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}

      {(detailLoading || detail) && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex justify-end bg-slate-950/50">
          <div className="flex h-full w-full max-w-lg flex-col bg-white shadow-2xl">
            <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">Transaction Details</h3>
              <button type="button" onClick={() => setDetail(null)} className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"><X className="h-5 w-5" /></button>
            </div>
            <div className="flex-1 space-y-5 overflow-y-auto p-6 text-sm">
              {detailLoading && <LoadingState label="Loading transaction…" />}
              {detail && (
                <>
                  <div className="space-y-2 rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs">
                    <div className="flex justify-between"><span className="text-slate-500">Booking</span><span className="font-semibold">{detail.payment.bookingNumber}</span></div>
                    <div className="flex justify-between"><span className="text-slate-500">Razorpay Order ID</span><span className="font-mono">{detail.payment.razorpayOrderId || '—'}</span></div>
                    <div className="flex justify-between"><span className="text-slate-500">Razorpay Payment ID</span><span className="font-mono">{detail.payment.razorpayPaymentId || '—'}</span></div>
                    <div className="flex justify-between"><span className="text-slate-500">Amount</span><span className="font-bold tabular-nums">{formatCurrencyINR(detail.payment.amountInr)}</span></div>
                    <div className="flex justify-between"><span className="text-slate-500">Refunded</span><span className="tabular-nums">{formatCurrencyINR(detail.totalRefundedInr)}</span></div>
                    <div className="flex justify-between"><span className="text-slate-500">Remaining Refundable</span><span className="font-bold tabular-nums">{formatCurrencyINR(detail.refundableRemainingInr)}</span></div>
                    <div className="flex justify-between"><span className="text-slate-500">Backend Signature</span><StatusBadge tone={detail.payment.signatureVerified ? 'success' : 'warning'}>{detail.payment.signatureVerified ? 'VERIFIED' : 'UNVERIFIED'}</StatusBadge></div>
                  </div>

                  {detail.payment.status === 'CAPTURED' && detail.payment.signatureVerified && Number(detail.refundableRemainingInr) > 0 && (
                    <form onSubmit={handleRefund} className="space-y-3 rounded-xl border border-slate-200 p-4">
                      <h4 className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-slate-600">
                        <RotateCcw className="h-3.5 w-3.5" />
                        Initiate Refund Record
                      </h4>
                      <p className="text-[11px] text-slate-500">Records an authorized INITIATED refund entry for backend/provider processing. Does not fabricate a bank settlement.</p>
                      <input type="number" step="0.01" min="0.01" max={detail.refundableRemainingInr} required value={refundAmount} onChange={(e) => setRefundAmount(e.target.value)} className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="Refund amount (INR)" />
                      <textarea rows={2} required minLength={5} value={refundReason} onChange={(e) => setRefundReason(e.target.value)} className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="Mandatory refund audit reason (min 5 chars)…" />
                      <Button type="submit" size="sm" disabled={refundBusy}>{refundBusy ? 'Recording…' : 'Initiate Refund'}</Button>
                    </form>
                  )}

                  <div>
                    <h4 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">Refund History</h4>
                    {(detail.refunds || []).length === 0 ? (
                      <p className="text-xs text-slate-400">No refunds recorded for this payment.</p>
                    ) : (
                      <div className="space-y-2">
                        {detail.refunds.map((r) => (
                          <div key={r.id} className="rounded-lg border border-slate-200 p-3 text-xs">
                            <div className="flex items-center justify-between">
                              <span className="font-semibold tabular-nums">{formatCurrencyINR(r.amountInr)}</span>
                              <StatusBadge tone={r.status === 'PROCESSED' ? 'success' : r.status === 'FAILED' ? 'danger' : 'warning'}>{r.status}</StatusBadge>
                            </div>
                            <p className="mt-1 text-slate-600">{r.reason}</p>
                            <p className="mt-1 text-[11px] text-slate-400">{formatDateTime(r.createdAt)}</p>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
