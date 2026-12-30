import { useCallback, useEffect, useState } from 'react';
import { ClipboardList, Eye, RefreshCw, Search, ShieldCheck, UserPlus, X, XCircle } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { adminApi } from '@/services/api/adminService';
import { BOOKING_STATUS, LOCAL_DEMO_MODE } from '@/constants/appConstants';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar, ReasonModal } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

const TERMINAL_STATUSES = ['COMPLETED', 'CANCELLED_BY_CUSTOMER', 'CANCELLED_BY_DRIVER', 'CANCELLED_BY_ADMIN', 'EXPIRED'];

export function AdminBookingsPage() {
  const toast = useAdminToast();
  const { accessToken } = useAuth();
  const demoPreview = LOCAL_DEMO_MODE && !accessToken;
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(!demoPreview);
  const [error, setError] = useState(null);

  const [detail, setDetail] = useState(null);
  const [verification, setVerification] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const [agents, setAgents] = useState([]);
  const [assignModal, setAssignModal] = useState(null);
  const [assignDriverId, setAssignDriverId] = useState('');
  const [assignNotes, setAssignNotes] = useState('');
  const [cancelModal, setCancelModal] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async (signal) => {
    if (demoPreview) {
      setLoading(false);
      setError(null);
      setResult({ items: [], totalPages: 0, totalElements: 0 });
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getBookings({ search, status, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [demoPreview, search, status, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const openDetail = async (bookingId) => {
    setDetail(null);
    setVerification(null);
    setDetailLoading(true);
    try {
      const [detRes, verRes] = await Promise.allSettled([
        adminApi.getBookingById(bookingId),
        adminApi.getDeliveryVerification(bookingId),
      ]);
      if (detRes.status === 'fulfilled') setDetail(detRes.value.data);
      else toast.error(formatErrorMessage(detRes.reason));
      if (verRes.status === 'fulfilled') setVerification(verRes.value.data);
      else toast.error(`Verification details unavailable: ${formatErrorMessage(verRes.reason)}`);
    } finally {
      setDetailLoading(false);
    }
  };

  const openAssign = async (booking) => {
    setAssignModal(booking);
    setAssignDriverId(booking.driverId || '');
    setAssignNotes('');
    try {
      const res = await adminApi.getAgents({ kycStatus: 'APPROVED', size: 100 });
      setAgents(res.data?.items || []);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    }
  };

  const handleAssignSubmit = async (e) => {
    e.preventDefault();
    if (!assignModal || !assignDriverId) return;
    setBusy(true);
    try {
      await adminApi.assignAgentToBooking(assignModal.id, { driverId: assignDriverId, notes: assignNotes.trim() || undefined });
      toast.success(`Agent assigned to ${assignModal.bookingNumber}.`);
      setAssignModal(null);
      load();
      if (detail?.summary?.id === assignModal.id) openDetail(assignModal.id);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleCancelConfirm = async (reason) => {
    if (!cancelModal) return;
    setBusy(true);
    try {
      await adminApi.cancelBooking(cancelModal.id, { reason });
      toast.success(`Booking ${cancelModal.bookingNumber} cancelled and audited.`);
      setCancelModal(null);
      load();
      if (detail?.summary?.id === cancelModal.id) openDetail(cancelModal.id);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const statusTone = (s) => {
    if (s === 'COMPLETED') return 'success';
    if (s?.startsWith('CANCELLED') || s === 'EXPIRED') return 'danger';
    if (s === 'IN_TRANSIT' || s === 'DRIVER_ASSIGNED' || s === 'ARRIVED_DROP') return 'info';
    return 'neutral';
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Booking Management"
        description="Search bookings, inspect route & fare breakdowns, assign/reassign agents, cancel with reason, and verify delivery proofs."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </Button>
        }
      />

      <div className="flex flex-wrap gap-3 rounded-xl border border-slate-200 bg-white p-4">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => { setPage(0); setSearch(e.target.value); }}
            placeholder="Search booking number or customer name…"
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <select
          value={status}
          onChange={(e) => { setPage(0); setStatus(e.target.value); }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">All statuses</option>
          {Object.values(BOOKING_STATUS).map((st) => (
            <option key={st} value={st}>{st}</option>
          ))}
        </select>
      </div>

      {demoPreview && <LocalDemoBanner moduleName="Booking Management" />}
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading bookings…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={ClipboardList} title="No bookings found" description="No bookings matched your current filters." />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Booking #</th>
                  <th className="px-4 py-3">Customer</th>
                  <th className="px-4 py-3">Agent</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Payment</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Created</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((b) => {
                  const terminal = TERMINAL_STATUSES.includes(b.status);
                  return (
                    <tr key={b.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{b.bookingNumber}</td>
                      <td className="px-4 py-3">{b.customerName}</td>
                      <td className="px-4 py-3">{b.driverName || 'Unassigned'}</td>
                      <td className="px-4 py-3 text-xs">{b.vehicleCategory}</td>
                      <td className="px-4 py-3 tabular-nums">{formatCurrencyINR(b.finalAmountInr ?? b.quotedAmountInr)}</td>
                      <td className="px-4 py-3"><StatusBadge tone={b.paymentStatus === 'CAPTURED' ? 'success' : 'neutral'}>{b.paymentStatus || 'PENDING'}</StatusBadge></td>
                      <td className="px-4 py-3"><StatusBadge tone={statusTone(b.status)}>{b.status}</StatusBadge></td>
                      <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(b.createdAt)}</td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex gap-1.5">
                          <Button variant="outline" size="sm" onClick={() => openDetail(b.id)}><Eye className="h-3.5 w-3.5" />View</Button>
                          {!terminal && (
                            <>
                              <Button variant="outline" size="sm" onClick={() => openAssign(b)}><UserPlus className="h-3.5 w-3.5" />{b.driverId ? 'Reassign' : 'Assign'}</Button>
                              <Button variant="outline" size="sm" onClick={() => setCancelModal(b)}><XCircle className="h-3.5 w-3.5" />Cancel</Button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}

      {(detailLoading || detail) && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex justify-end bg-slate-950/50">
          <div className="flex h-full w-full max-w-xl flex-col bg-white shadow-2xl">
            <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">Booking Detail</h3>
              <button type="button" onClick={() => setDetail(null)} className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"><X className="h-5 w-5" /></button>
            </div>
            <div className="flex-1 space-y-5 overflow-y-auto p-6 text-xs">
              {detailLoading && <LoadingState label="Loading booking…" />}
              {detail && (
                <>
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 space-y-1.5">
                    <div className="flex items-center justify-between">
                      <span className="font-display text-base font-bold text-[#0B1F4B]">{detail.summary.bookingNumber}</span>
                      <StatusBadge tone={statusTone(detail.summary.status)}>{detail.summary.status}</StatusBadge>
                    </div>
                    <p>Customer: <strong>{detail.summary.customerName}</strong> · Agent: <strong>{detail.summary.driverName || 'Unassigned'}</strong></p>
                    <p>Goods: {detail.goodsDescription || '—'} · Distance: {detail.estimatedDistanceKm ?? '—'} km</p>
                  </div>

                  <div className="rounded-xl border border-slate-200 p-4 space-y-1.5">
                    <h4 className="font-bold uppercase tracking-wider text-slate-500">Fare Breakdown</h4>
                    <div className="flex justify-between"><span>Base Fare</span><span className="tabular-nums">{formatCurrencyINR(detail.baseFareInr)}</span></div>
                    <div className="flex justify-between"><span>Distance Fare</span><span className="tabular-nums">{formatCurrencyINR(detail.distanceFareInr)}</span></div>
                    <div className="flex justify-between"><span>Waiting Charge</span><span className="tabular-nums">{formatCurrencyINR(detail.waitingChargeInr)}</span></div>
                    <div className="flex justify-between"><span>Tax</span><span className="tabular-nums">{formatCurrencyINR(detail.taxInr)}</span></div>
                    <div className="flex justify-between border-t border-slate-100 pt-1.5 font-bold"><span>Total</span><span className="tabular-nums">{formatCurrencyINR(detail.totalFareInr ?? detail.summary.quotedAmountInr)}</span></div>
                  </div>

                  {verification && (
                    <div className="rounded-xl border border-slate-200 p-4 space-y-1.5">
                      <h4 className="inline-flex items-center gap-1.5 font-bold uppercase tracking-wider text-slate-500"><ShieldCheck className="h-3.5 w-3.5 text-emerald-600" />Delivery Verification</h4>
                      <p>Pickup OTP Verified: <strong>{verification.pickupOtpVerified ? 'YES' : 'NO'}</strong></p>
                      <p>Recipient: {verification.recipientName || '—'} · Photo Proof: {verification.hasPhotoProof ? 'Attached' : 'None'} · Signature: {verification.hasSignatureProof ? 'Attached' : 'None'}</p>
                      {verification.cashCollectedConfirmed && <p>COD Collected: {formatCurrencyINR(verification.cashCollectedInr)}</p>}
                    </div>
                  )}

                  <div>
                    <h4 className="mb-2 font-bold uppercase tracking-wider text-slate-500">Route Stops</h4>
                    <div className="space-y-1.5">
                      {(detail.stops || []).map((st) => (
                        <div key={st.id} className="rounded-lg border border-slate-200 p-2.5">
                          <span className="font-semibold text-[#0B1F4B]">{st.stopType} #{st.sequenceOrder + 1}:</span> {st.addressLine}
                        </div>
                      ))}
                    </div>
                  </div>

                  <div>
                    <h4 className="mb-2 font-bold uppercase tracking-wider text-slate-500">Status History</h4>
                    <div className="space-y-1.5">
                      {(detail.history || []).map((h) => (
                        <div key={h.id} className="rounded-lg border border-slate-100 bg-slate-50 p-2.5">
                          <strong>{h.fromStatus || 'NEW'} → {h.toStatus}</strong> · <span className="text-slate-500">{formatDateTime(h.createdAt)}</span>
                          {h.reason && <p className="mt-0.5 text-slate-600">{h.reason}</p>}
                        </div>
                      ))}
                    </div>
                  </div>
                </>
              )}
            </div>
          </div>
        </div>
      )}

      {assignModal && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4">
          <form onSubmit={handleAssignSubmit} className="w-full max-w-md space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl">
            <h3 className="font-display text-lg font-bold text-[#0B1F4B]">Assign Verified Agent</h3>
            <p className="text-xs text-slate-600">Booking <strong>{assignModal.bookingNumber}</strong> — only KYC-approved active agents appear below.</p>
            <select required value={assignDriverId} onChange={(e) => setAssignDriverId(e.target.value)} className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm">
              <option value="">Select an approved agent…</option>
              {agents.map((a) => (
                <option key={a.driverId} value={a.driverId}>{a.fullName} ({a.availabilityStatus}) — {a.operatingCity}</option>
              ))}
            </select>
            <textarea rows={2} value={assignNotes} onChange={(e) => setAssignNotes(e.target.value)} placeholder="Assignment notes (optional)…" className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
            <div className="flex justify-end gap-2">
              <Button variant="outline" size="sm" onClick={() => setAssignModal(null)} disabled={busy}>Cancel</Button>
              <Button type="submit" size="sm" disabled={busy || !assignDriverId}>{busy ? 'Assigning…' : 'Confirm Assignment'}</Button>
            </div>
          </form>
        </div>
      )}

      <ReasonModal
        open={Boolean(cancelModal)}
        title={`Cancel Booking ${cancelModal?.bookingNumber}`}
        description="This validates the booking state transition on the backend and records an immutable audit log entry."
        confirmLabel="Cancel Booking"
        submitting={busy}
        onCancel={() => setCancelModal(null)}
        onConfirm={handleCancelConfirm}
      />
    </div>
  );
}
