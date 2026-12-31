import { useCallback, useEffect, useState } from 'react';
import { Lock, RefreshCw, ShieldAlert } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminAuditLogsPage() {
  const [search, setSearch] = useState('');
  const [actionFilter, setActionFilter] = useState('');
  const [resourceFilter, setResourceFilter] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.searchAuditLogs({ search, action: actionFilter, resourceType: resourceFilter, page, size: 25 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [search, actionFilter, resourceFilter, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Immutable Admin Audit Logs"
        description="Append-only security ledger of all privileged administrative actions. Records cannot be edited or deleted."
        actions={
          <div className="flex items-center gap-2">
            <StatusBadge tone="neutral">
              <Lock className="mr-1 inline h-3 w-3" />
              Read-Only Ledger
            </StatusBadge>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="Admin Audit Logs" />

      <div className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:grid-cols-3">
        <input type="search" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0); }} placeholder="Search action, resource, or reason…" className="rounded-lg border border-slate-300 px-3 py-2 text-sm" />
        <input type="text" value={actionFilter} onChange={(e) => { setActionFilter(e.target.value); setPage(0); }} placeholder="Filter action (e.g., ASSIGN_AGENT)" className="rounded-lg border border-slate-300 px-3 py-2 text-sm" />
        <input type="text" value={resourceFilter} onChange={(e) => { setResourceFilter(e.target.value); setPage(0); }} placeholder="Filter resource (e.g., BOOKING)" className="rounded-lg border border-slate-300 px-3 py-2 text-sm" />
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading immutable audit logs…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={ShieldAlert} title="No audit logs found" description="No privileged actions matched your current filter." />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-xs">
              <thead className="bg-slate-50 text-left font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Timestamp</th>
                  <th className="px-4 py-3">Action</th>
                  <th className="px-4 py-3">Resource</th>
                  <th className="px-4 py-3">Admin ID</th>
                  <th className="px-4 py-3">Reason &amp; Metadata</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((log) => (
                  <tr key={log.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 whitespace-nowrap text-slate-600">{formatDateTime(log.createdAt)}</td>
                    <td className="px-4 py-3"><StatusBadge tone="info">{log.action}</StatusBadge></td>
                    <td className="px-4 py-3">
                      <p className="font-semibold text-[#0B1F4B]">{log.resourceType}</p>
                      <p className="font-mono text-[10px] text-slate-400">{log.resourceId || '—'}</p>
                    </td>
                    <td className="px-4 py-3 font-mono text-[11px] text-slate-500">{log.adminUserId}</td>
                    <td className="px-4 py-3">
                      <p className="text-slate-800">{log.reason || '—'}</p>
                      {log.metadata && Object.keys(log.metadata).length > 0 && (
                        <pre className="mt-1 max-w-md overflow-x-auto rounded bg-slate-100 p-1.5 font-mono text-[10px] text-slate-600">
                          {JSON.stringify(log.metadata)}
                        </pre>
                      )}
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
