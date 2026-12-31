import { useCallback, useEffect, useState } from 'react';
import { Bell, Check, CheckCheck, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { useAuth } from '@/hooks/useAuth';
import { customerNotificationService } from '@/services/api/customerNotificationService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';

function toneForCategory(category) {
  if (category === 'PAYMENT') return 'success';
  if (category === 'DELIVERY_OTP' || category === 'PICKUP_OTP') return 'warning';
  if (category === 'BOOKING') return 'info';
  return 'neutral';
}

export function CustomerNotificationsPage() {
  const { isCustomerPreview } = useAuth();
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [data, setData] = useState({ items: [], totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false });
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [markingAll, setMarkingAll] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async (signal) => {
    if (isCustomerPreview) {
      setLoading(false);
      setData({ items: [], totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false });
      setUnreadCount(0);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const [pageRes, count] = await Promise.all([
        customerNotificationService.list({ unreadOnly, page, size: 20 }, signal),
        customerNotificationService.getUnreadCount(signal),
      ]);
      setData(pageRes || { items: [], totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false });
      setUnreadCount(count);
    } catch (err) {
      if (err?.name === 'CanceledError' || err?.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [unreadOnly, page, isCustomerPreview]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const handleMarkRead = async (id) => {
    setBusyId(id);
    setError('');
    try {
      await customerNotificationService.markAsRead(id);
      await load();
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const handleMarkAllRead = async () => {
    setMarkingAll(true);
    setError('');
    try {
      await customerNotificationService.markAllAsRead();
      await load();
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setMarkingAll(false);
    }
  };

  const items = Array.isArray(data.items) ? data.items : [];

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <div className="flex items-center gap-2">
            <h2 className="font-display text-xl font-bold text-slate-900">Notifications</h2>
            {unreadCount > 0 && (
              <StatusBadge tone="warning">{unreadCount} unread</StatusBadge>
            )}
          </div>
          <p className="mt-1 text-sm text-slate-500">
            Booking, agent assignment, pickup, transit, delivery OTP, payment, and cancellation updates.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Button
            variant={unreadOnly ? 'primary' : 'outline'}
            size="sm"
            onClick={() => { setUnreadOnly((v) => !v); setPage(0); }}
          >
            {unreadOnly ? 'Showing Unread' : 'Unread Only'}
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={handleMarkAllRead}
            disabled={markingAll || unreadCount === 0 || isCustomerPreview}
          >
            <CheckCheck className="h-4 w-4" />
            Mark All Read
          </Button>
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </Button>
        </div>
      </div>

      {error && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <span>{error}</span>
          <Button size="sm" variant="outline" onClick={() => load()}>
            Retry
          </Button>
        </div>
      )}

      {loading ? (
        <LoadingState label="Loading notifications…" />
      ) : items.length === 0 ? (
        <EmptyState
          icon={Bell}
          title={unreadOnly ? 'All caught up' : 'No notifications yet'}
          description="Updates for your bookings, assigned delivery partners, payments, and delivery milestones will appear here."
        />
      ) : (
        <div className="space-y-3">
          {items.map((item) => (
            <article
              key={item.id}
              className={`flex flex-col gap-3 rounded-2xl border p-4 shadow-sm transition sm:flex-row sm:items-start sm:justify-between ${
                item.read ? 'border-slate-200 bg-white' : 'border-brand-200 bg-blue-50/50'
              }`}
            >
              <div className="min-w-0 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <StatusBadge tone={toneForCategory(item.category)}>{item.category}</StatusBadge>
                  {!item.read && (
                    <span className="inline-block h-2 w-2 rounded-full bg-brand-600" aria-label="Unread" />
                  )}
                  <span className="text-xs text-slate-500">{formatDateTime(item.createdAt)}</span>
                </div>
                <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
                <p className="text-xs text-slate-600">{item.body}</p>
              </div>
              {!item.read && (
                <Button
                  size="sm"
                  variant="outline"
                  disabled={busyId === item.id}
                  onClick={() => handleMarkRead(item.id)}
                >
                  <Check className="h-3.5 w-3.5" />
                  Mark Read
                </Button>
              )}
            </article>
          ))}

          {data.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs text-slate-600">
              <span>Page {page + 1} of {data.totalPages} ({data.totalElements} total)</span>
              <div className="flex gap-2">
                <Button size="sm" variant="outline" disabled={!data.hasPrevious} onClick={() => setPage((p) => Math.max(0, p - 1))}>
                  Previous
                </Button>
                <Button size="sm" variant="outline" disabled={!data.hasNext} onClick={() => setPage((p) => p + 1)}>
                  Next
                </Button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
