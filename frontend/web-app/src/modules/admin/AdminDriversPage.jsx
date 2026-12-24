import { useCallback, useEffect, useState } from 'react';
import { RefreshCw, Search, UserCog } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminDriversPage() {
  const [search, setSearch] = useState('');
  const [kycStatus, setKycStatus] = useState('');
  const [availability, setAvailability] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getDrivers({ search, kycStatus, availability, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [search, kycStatus, availability, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const kycTone = (s) => (s === 'APPROVED' ? 'success' : s === 'REJECTED' ? 'danger' : 'warning');

  return (
    <div className="space-y-6">
      <PageHeader
        title="Driver Management"
        description="Monitor verified fleet partners, KYC status, availability, and completed trip counts."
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
            placeholder="Search driver name, email, or license…"
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <select
          value={kycStatus}
          onChange={(e) => {
            setPage(0);
            setKycStatus(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">All KYC statuses</option>
          <option value="NOT_SUBMITTED">NOT_SUBMITTED</option>
          <option value="PENDING">PENDING</option>
          <option value="APPROVED">APPROVED</option>
          <option value="REJECTED">REJECTED</option>
        </select>
        <select
          value={availability}
          onChange={(e) => {
            setPage(0);
            setAvailability(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">All availability</option>
          <option value="ONLINE">ONLINE</option>
          <option value="ON_TRIP">ON_TRIP</option>
          <option value="OFFLINE">OFFLINE</option>
        </select>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading drivers…" />}

      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={UserCog} title="No drivers found" description="No driver partners matched your current filters." />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">License</th>
                  <th className="px-4 py-3">City</th>
                  <th className="px-4 py-3">KYC</th>
                  <th className="px-4 py-3">Availability</th>
                  <th className="px-4 py-3">Trips</th>
                  <th className="px-4 py-3">Rating</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((d) => (
                  <tr key={d.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-[#0B1F4B]">{d.fullName}</p>
                      <p className="text-xs text-slate-500">{d.phone || d.email || '—'}</p>
                    </td>
                    <td className="px-4 py-3 text-slate-700">{d.licenseNumber || '—'}</td>
                    <td className="px-4 py-3 text-slate-700">{d.operatingCity}</td>
                    <td className="px-4 py-3"><StatusBadge tone={kycTone(d.kycStatus)}>{d.kycStatus}</StatusBadge></td>
                    <td className="px-4 py-3"><StatusBadge tone={d.availabilityStatus === 'ONLINE' ? 'success' : 'neutral'}>{d.availabilityStatus}</StatusBadge></td>
                    <td className="px-4 py-3 tabular-nums">{d.completedTripsCount}</td>
                    <td className="px-4 py-3 tabular-nums">{d.ratingAvg}</td>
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
