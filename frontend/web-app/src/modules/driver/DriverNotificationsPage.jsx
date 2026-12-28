import { useCallback, useEffect, useState } from 'react';
import { Bell, CheckCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import * as driverProfileService from '@/services/driver/driverProfileService';
import { cn, formatErrorMessage } from '@/utils/formatters';

const DATE_FORMATTER = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

function formatTimestamp(isoString) {
  if (!isoString) return 'Just now';
  const parsed = new Date(isoString);
  if (Number.isNaN(parsed.getTime())) return isoString;
  return DATE_FORMATTER.format(parsed);
}

export function DriverNotificationsPage() {
  const [notifications, setNotifications] = useState([]);
  const [filter, setFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [markingId, setMarkingId] = useState(null);
  const [actionError, setActionError] = useState(null);

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await driverProfileService.getNotifications();
      setNotifications(Array.isArray(response.data) ? response.data : []);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications]);

  const handleMarkRead = async (notificationId) => {
    setMarkingId(notificationId);
    setActionError(null);
    try {
      const response = await driverProfileService.markNotificationRead(notificationId);
      setNotifications((prev) =>
        prev.map((item) =>
          item.id === notificationId
            ? {
                ...item,
                isRead: true,
                readAt: response.data?.readAt || new Date().toISOString(),
              }
            : item
        )
      );
    } catch (err) {
      setActionError(formatErrorMessage(err));
    } finally {
      setMarkingId(null);
    }
  };

  const unreadCount = notifications.filter((item) => !item.isRead).length;
  const visibleItems =
    filter === 'UNREAD'
      ? notifications.filter((item) => !item.isRead)
      : notifications;

  if (loading) {
    return <DriverLoadingState label="Loading driver alerts…" />;
  }

  if (error) {
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load driver alerts"
        onRetry={loadNotifications}
      />
    );
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-display text-2xl font-bold text-slate-900">
            Driver Alerts
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Dispatch offers, KYC verification updates, and payout settlement notifications.
          </p>
        </div>

        <div className="inline-flex rounded-lg border border-slate-200 bg-white p-1">
          {[
            { key: 'ALL', label: `All (${notifications.length})` },
            { key: 'UNREAD', label: `Unread (${unreadCount})` },
          ].map((tab) => (
            <button
              key={tab.key}
              type="button"
              onClick={() => setFilter(tab.key)}
              className={cn(
                'rounded-md px-3 py-1.5 text-xs font-semibold transition',
                filter === tab.key
                  ? 'bg-brand-600 text-white'
                  : 'text-slate-600 hover:text-slate-900'
              )}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {actionError && (
        <div
          role="alert"
          className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-2.5 text-xs text-rose-700"
        >
          {actionError}
        </div>
      )}

      {visibleItems.length === 0 ? (
        <EmptyState
          icon={Bell}
          title={
            filter === 'UNREAD'
              ? 'All caught up'
              : 'No driver alerts yet'
          }
          description={
            filter === 'UNREAD'
              ? 'You have no unread dispatch, KYC, or payout alerts.'
              : 'Notifications for dispatch offers and payouts will appear here.'
          }
        />
      ) : (
        <ul className="space-y-3">
          {visibleItems.map((item) => (
            <li
              key={item.id}
              className={cn(
                'rounded-xl border bg-white p-4 shadow-sm transition',
                item.isRead
                  ? 'border-slate-200'
                  : 'border-brand-200 bg-brand-50/30'
              )}
            >
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-sm font-semibold text-slate-900">
                      {item.title}
                    </h3>
                    <StatusBadge tone={item.isRead ? 'neutral' : 'info'}>
                      {item.isRead ? 'Read' : 'Unread'}
                    </StatusBadge>
                    {item.channel && (
                      <StatusBadge tone="neutral">{item.channel}</StatusBadge>
                    )}
                  </div>
                  <p className="text-sm text-slate-600">{item.body}</p>
                  <p className="text-xs text-slate-400">
                    {formatTimestamp(item.createdAt)}
                  </p>
                </div>

                {!item.isRead && (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={markingId === item.id}
                    onClick={() => handleMarkRead(item.id)}
                  >
                    <CheckCheck className="h-3.5 w-3.5" />
                    {markingId === item.id ? 'Marking…' : 'Mark as read'}
                  </Button>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
