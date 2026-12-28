import { useCallback, useEffect, useState } from 'react';
import { ClipboardList, RefreshCw, Search } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { adminApi } from '@/services/api/adminService';
import { BOOKING_STATUS, LOCAL_DEMO_MODE } from '@/constants/appConstants';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminBookingsPage() {
  const { accessToken } = useAuth();
  const demoPreview = LOCAL_DEMO_MODE && !accessToken;
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(!demoPreview);
  const [error, setError] = useState(null);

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

  const statusTone = (s) => {
    if (s === 'COMPLETED') return 'success';
    if (s?.startsWith('CANCELLED')) return 'danger';
    if (s === 'IN_TRANSIT' || s === 'DRIVER_ASSIGNED') return 'info';
    return 'neutral';
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Booking Management"
        description="Search bookings, filter by lifecycle status, and monitor payment status across Bengaluru."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className="h-3.5 w-3.5" />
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
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
            placeholder="Search booking number or customer name…"
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <select
          value={status}
          onChange={(e) => {
            setPage(0);
            setStatus(e.target.value);
          }}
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
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">Two-Wheeler</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Payment</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((b) => (
                  <tr key={b.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{b.bookingNumber}</td>
                    <td className="px-4 py-3">{b.customerName}</td>
                    <td className="px-4 py-3">{b.driverName || 'Unassigned'}</td>
                    <td className="px-4 py-3">{b.vehicleCategory}</td>
                    <td className="px-4 py-3 tabular-nums">{formatCurrencyINR(b.finalAmountInr ?? b.quotedAmountInr)}</td>
                    <td className="px-4 py-3"><StatusBadge tone={b.paymentStatus === 'CAPTURED' ? 'success' : 'neutral'}>{b.paymentStatus || 'PENDING'}</StatusBadge></td>
                    <td className="px-4 py-3"><StatusBadge tone={statusTone(b.status)}>{b.status}</StatusBadge></td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(b.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}
    </div>
  );
}
