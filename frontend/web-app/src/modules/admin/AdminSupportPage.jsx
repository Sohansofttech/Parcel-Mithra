import { useCallback, useEffect, useState } from 'react';
import { LifeBuoy, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminSupportPage() {
  const [tab, setTab] = useState('tickets');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res =
        tab === 'tickets'
          ? await adminApi.getSupportTickets({ page, size: 20 }, signal)
          : await adminApi.getDisputes({ page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [tab, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Support & Disputes"
        description="Track customer and driver escalations alongside booking/payment disputes."
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className="h-3.5 w-3.5" />Refresh</Button>}
      />

      <div className="flex gap-2">
        <Button variant={tab === 'tickets' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('tickets'); setPage(0); }}>
          Support Tickets
        </Button>
        <Button variant={tab === 'disputes' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('disputes'); setPage(0); }}>
          Disputes
        </Button>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label={`Loading ${tab}…`} />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={LifeBuoy} title={`No ${tab} found`} description="All clear — no open items returned by the API." />
      )}
      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">{tab === 'tickets' ? 'Ticket #' : 'Booking #'}</th>
                  <th className="px-4 py-3">{tab === 'tickets' ? 'Subject' : 'Reason'}</th>
                  <th className="px-4 py-3">{tab === 'tickets' ? 'Priority' : 'Description'}</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((row) => (
                  <tr key={row.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{tab === 'tickets' ? row.ticketNumber : row.bookingNumber}</td>
                    <td className="px-4 py-3">{tab === 'tickets' ? row.subject : row.reasonCode}</td>
                    <td className="px-4 py-3">{tab === 'tickets' ? row.priority : row.description}</td>
                    <td className="px-4 py-3"><StatusBadge tone={row.status === 'OPEN' ? 'warning' : 'info'}>{row.status}</StatusBadge></td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(row.createdAt)}</td>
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
