import { useCallback, useEffect, useState } from 'react';
import { RefreshCw, Search, Truck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminVehiclesPage() {
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getVehicles({ search, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [search, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Vehicle Fleet"
        description="Inspect registered vehicles, categories, assigned drivers, payload capacity, and compliance status."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        }
      />
      <div className="rounded-xl border border-slate-200 bg-white p-4">
        <div className="relative max-w-md">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
            placeholder="Search registration number or driver…"
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
      </div>
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading fleet vehicles…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={Truck} title="No vehicles registered" description="No fleet vehicles matched your filter." />
      )}
      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Registration</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">Payload (kg)</th>
                  <th className="px-4 py-3">Compliance</th>
                  <th className="px-4 py-3">Availability</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((v) => (
                  <tr key={v.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{v.registrationNumber}</td>
                    <td className="px-4 py-3">{v.categoryName}</td>
                    <td className="px-4 py-3">{v.driverName}</td>
                    <td className="px-4 py-3 tabular-nums">{v.payloadCapacityKg}</td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={v.complianceStatus === 'APPROVED' ? 'success' : v.complianceStatus === 'REJECTED' ? 'danger' : 'warning'}>
                        {v.complianceStatus}
                      </StatusBadge>
                    </td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={v.available ? 'success' : 'neutral'}>{v.available ? 'AVAILABLE' : 'UNAVAILABLE'}</StatusBadge>
                    </td>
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
