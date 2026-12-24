import { useCallback, useEffect, useState } from 'react';
import { Bell, Check, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminNotificationsPage() {
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getNotifications({ unreadOnly, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [unreadOnly, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const markRead = async (id) => {
    try {
      await adminApi.markNotificationRead(id);
      load();
    } catch (err) {
      setError(formatErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Operational Notifications"
        description="Alerts scoped strictly to the authenticated Super Admin account."
        actions={
          <>
            <label className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700">
              <input
                type="checkbox"
                checked={unreadOnly}
                onChange={(e) => { setPage(0); setUnreadOnly(e.target.checked); }}
              />
              Unread only
            </label>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className="h-3.5 w-3.5" />Refresh</Button>
          </>
        }
      />
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading notifications…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={Bell} title="No notifications" description="You are all caught up." />
      )}
      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <ul className="divide-y divide-slate-200">
            {result.items.map((n) => (
              <li key={n.id} className="flex flex-wrap items-start justify-between gap-4 p-4">
                <div className="space-y-1">
                  <div className="flex items-center gap-2">
                    <h3 className="text-sm font-semibold text-[#0B1F4B]">{n.title}</h3>
                    {!n.read && <StatusBadge tone="info">UNREAD</StatusBadge>}
                  </div>
                  <p className="text-sm text-slate-600">{n.body}</p>
                  <p className="text-xs text-slate-400">{n.category} · {formatDateTime(n.createdAt)}</p>
                </div>
                {!n.read && (
                  <Button variant="outline" size="sm" onClick={() => markRead(n.id)}>
                    <Check className="h-3.5 w-3.5" />
                    Mark read
                  </Button>
                )}
              </li>
            ))}
          </ul>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}
    </div>
  );
}
