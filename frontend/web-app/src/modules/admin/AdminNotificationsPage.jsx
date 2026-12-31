import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bell, CheckCheck, Megaphone, RefreshCw, Search, Send } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { ROUTES } from '@/constants/appConstants';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';
import { useAdminRealtime } from './context/AdminRealtimeContext';

const CATEGORIES = [
  'ALL',
  'BOOKINGS',
  'CUSTOMERS',
  'DRIVERS',
  'KYC',
  'VEHICLES',
  'PAYMENTS',
  'COD',
  'PAYOUTS',
  'SUPPORT',
  'SYSTEM_ALERTS',
];

function resolveActionUrl(notification) {
  if (notification?.actionUrl && notification.actionUrl.startsWith('/super-admin')) {
    return notification.actionUrl;
  }
  const cat = String(notification?.category || '').toUpperCase();
  if (cat.startsWith('BOOKING')) return ROUTES.SUPER_ADMIN_BOOKINGS;
  if (cat.startsWith('CUSTOMER')) return ROUTES.SUPER_ADMIN_CUSTOMERS;
  if (cat.startsWith('DRIVER')) return ROUTES.SUPER_ADMIN_DRIVERS;
  if (cat === 'KYC') return ROUTES.SUPER_ADMIN_KYC;
  if (cat.startsWith('VEHICLE')) return ROUTES.SUPER_ADMIN_VEHICLES;
  if (cat.startsWith('PAYMENT')) return ROUTES.SUPER_ADMIN_PAYMENTS;
  if (cat === 'COD' || cat.startsWith('PAYOUT')) return ROUTES.SUPER_ADMIN_PAYOUTS;
  if (cat === 'SUPPORT') return ROUTES.SUPER_ADMIN_SUPPORT;
  return null;
}

function severityTone(severity, category) {
  const s = String(severity || '').toUpperCase();
  if (s === 'CRITICAL') return 'danger';
  if (s === 'WARNING') return 'warning';
  if (String(category || '').toUpperCase() === 'SYSTEM_ALERTS') return 'warning';
  return 'info';
}

export function AdminNotificationsPage() {
  const toast = useAdminToast();
  const navigate = useNavigate();
  const { unreadCount, connected, lastNotification, refreshUnreadCount, decrementUnread, setUnreadCount } =
    useAdminRealtime();

  const [tab, setTab] = useState('inbox');
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [category, setCategory] = useState('ALL');
  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [annTitle, setAnnTitle] = useState('');
  const [annMessage, setAnnMessage] = useState('');
  const [annRole, setAnnRole] = useState('ALL');
  const [annSeverity, setAnnSeverity] = useState('INFO');
  const [bcTitle, setBcTitle] = useState('');
  const [bcBody, setBcBody] = useState('');
  const [bcRole, setBcRole] = useState('CUSTOMER');
  const [bcCategory, setBcCategory] = useState('SYSTEM_ALERTS');
  const [busy, setBusy] = useState(false);

  // Debounce search input
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setSearchQuery(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const load = useCallback(
    async (signal) => {
      if (tab === 'broadcast') {
        setLoading(false);
        return;
      }
      setLoading(true);
      setError(null);
      try {
        const res =
          tab === 'inbox'
            ? await adminApi.getNotifications(
                {
                  unreadOnly,
                  category: category === 'ALL' ? undefined : category,
                  search: searchQuery || undefined,
                  page,
                  size: 20,
                },
                signal
              )
            : await adminApi.getAnnouncements({ page, size: 20 }, signal);
        setResult(res?.data || { items: [], totalPages: 0, totalElements: 0 });
      } catch (err) {
        if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
        setError(formatErrorMessage(err));
      } finally {
        setLoading(false);
      }
    },
    [tab, unreadOnly, category, searchQuery, page]
  );

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  // Prepend new SSE notifications directly without manual refresh
  useEffect(() => {
    if (!lastNotification || tab !== 'inbox' || page !== 0) return;
    if (category !== 'ALL' && String(lastNotification.category || '').toUpperCase() !== category) return;
    if (searchQuery) {
      const hay = `${lastNotification.title || ''} ${lastNotification.body || ''} ${lastNotification.category || ''}`.toLowerCase();
      if (!hay.includes(searchQuery.toLowerCase())) return;
    }
    setResult((prev) => {
      const items = Array.isArray(prev.items) ? prev.items : [];
      if (items.some((item) => item.id === lastNotification.id)) return prev;
      return {
        ...prev,
        totalElements: (prev.totalElements || 0) + 1,
        items: [lastNotification, ...items].slice(0, 20),
      };
    });
  }, [lastNotification, tab, page, category, searchQuery]);

  const markRead = async (id, silent = false) => {
    try {
      await adminApi.markNotificationRead(id);
      setResult((prev) => ({
        ...prev,
        items: (prev.items || []).map((item) =>
          item.id === id ? { ...item, read: true, readAt: new Date().toISOString() } : item
        ),
      }));
      decrementUnread(1);
      if (!silent) toast.success('Notification marked as read.');
      if (unreadOnly) load();
    } catch (err) {
      if (!silent) toast.error(formatErrorMessage(err));
    }
  };

  const markAllRead = async () => {
    setBusy(true);
    try {
      await adminApi.markAllNotificationsRead();
      setResult((prev) => ({
        ...prev,
        items: (prev.items || []).map((item) => ({
          ...item,
          read: true,
          readAt: item.readAt || new Date().toISOString(),
        })),
      }));
      setUnreadCount(0);
      toast.success('All notifications marked as read.');
      if (unreadOnly) load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const openNotification = async (n) => {
    if (!n.read) {
      await markRead(n.id, true);
    }
    const target = resolveActionUrl(n);
    if (target) {
      navigate(target);
    }
  };

  const submitAnnouncement = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await adminApi.createAnnouncement({
        title: annTitle,
        message: annMessage,
        targetRole: annRole,
        severity: annSeverity,
      });
      toast.success('Announcement published.');
      setAnnTitle('');
      setAnnMessage('');
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const toggleAnn = async (a) => {
    try {
      await adminApi.toggleAnnouncement(a.id, !a.active);
      toast.success(`Announcement ${!a.active ? 'activated' : 'deactivated'}.`);
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    }
  };

  const submitBroadcast = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      const res = await adminApi.broadcastNotification({
        title: bcTitle,
        body: bcBody,
        targetRole: bcRole,
        category: bcCategory,
      });
      toast.success(`Broadcast sent to ${res.data?.recipientCount ?? 0} active recipient(s).`);
      setBcTitle('');
      setBcBody('');
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Notification Centre & Announcements"
        description="Real-time operational alerts from Customer and Driver portals, plus role-targeted announcements."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <span
              className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-semibold ${
                connected
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                  : 'border-amber-200 bg-amber-50 text-amber-700'
              }`}
            >
              <span className={`h-1.5 w-1.5 rounded-full ${connected ? 'bg-emerald-500' : 'bg-amber-500'}`} />
              {connected ? 'Live' : 'Auto-sync'}
            </span>
            {tab === 'inbox' && (
              <Button variant="outline" size="sm" onClick={markAllRead} disabled={busy || unreadCount === 0}>
                <CheckCheck className="h-3.5 w-3.5" />
                Mark all read
              </Button>
            )}
            <Button
              variant="outline"
              size="sm"
              onClick={() => {
                load();
                refreshUnreadCount();
              }}
              disabled={loading}
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="Notifications & Announcements" />

      <div className="flex flex-wrap gap-2">
        <Button
          variant={tab === 'inbox' ? 'primary' : 'outline'}
          size="sm"
          onClick={() => {
            setTab('inbox');
            setPage(0);
          }}
        >
          Operational Inbox {unreadCount > 0 ? `(${unreadCount})` : ''}
        </Button>
        <Button
          variant={tab === 'announcements' ? 'primary' : 'outline'}
          size="sm"
          onClick={() => {
            setTab('announcements');
            setPage(0);
          }}
        >
          Announcements
        </Button>
        <Button variant={tab === 'broadcast' ? 'primary' : 'outline'} size="sm" onClick={() => setTab('broadcast')}>
          Send Broadcast
        </Button>
      </div>

      {tab === 'inbox' && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center gap-3 rounded-xl border border-slate-200 bg-white p-3 shadow-sm">
            <div className="relative min-w-[220px] flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                aria-label="Search notifications"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search title, description, or category…"
                className="w-full rounded-lg border border-slate-300 py-1.5 pl-9 pr-3 text-sm focus:border-brand-600 focus:outline-none"
              />
            </div>
            <select
              aria-label="Filter by category"
              value={category}
              onChange={(e) => {
                setCategory(e.target.value);
                setPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700"
            >
              {CATEGORIES.map((cat) => (
                <option key={cat} value={cat}>
                  {cat === 'ALL' ? 'All Categories' : cat.replace('_', ' ')}
                </option>
              ))}
            </select>
            <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-medium text-slate-700">
              <input
                type="checkbox"
                checked={unreadOnly}
                onChange={(e) => {
                  setUnreadOnly(e.target.checked);
                  setPage(0);
                }}
              />
              Unread only
            </label>
          </div>

          <ApiErrorBanner message={error} onRetry={() => load()} />
          {loading && <LoadingState label="Loading notifications…" />}
          {!loading && !error && result.items.length === 0 && (
            <EmptyState
              icon={Bell}
              title="No notifications found"
              description={
                unreadOnly || category !== 'ALL' || searchQuery
                  ? 'Try clearing your filters or search query.'
                  : 'You are all caught up.'
              }
            />
          )}
          {!loading && result.items.length > 0 && (
            <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
              <ul className="divide-y divide-slate-200">
                {result.items.map((n) => {
                  const target = resolveActionUrl(n);
                  return (
                    <li
                      key={n.id}
                      className={`flex flex-wrap items-start justify-between gap-3 p-4 transition ${
                        n.read ? 'bg-white' : 'bg-blue-50/50'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => openNotification(n)}
                        className={`min-w-0 flex-1 text-left ${target ? 'cursor-pointer hover:opacity-90' : 'cursor-default'}`}
                      >
                        <div className="flex flex-wrap items-center gap-2">
                          <StatusBadge tone={severityTone(n.severity, n.category)}>{n.category}</StatusBadge>
                          <StatusBadge tone={n.read ? 'neutral' : 'info'}>{n.read ? 'READ' : 'UNREAD'}</StatusBadge>
                          <span className="text-sm font-semibold text-[#0B1F4B]">{n.title}</span>
                        </div>
                        <p className="mt-1 text-xs text-slate-600">{n.body}</p>
                        <p className="mt-1 text-[11px] text-slate-400">
                          {formatDateTime(n.createdAt)}
                          {target ? ' · Click to open record' : ''}
                        </p>
                      </button>
                      {!n.read && (
                        <Button variant="outline" size="sm" onClick={() => markRead(n.id)}>
                          Mark read
                        </Button>
                      )}
                    </li>
                  );
                })}
              </ul>
              <PaginationBar
                page={page}
                totalPages={result.totalPages}
                totalElements={result.totalElements}
                onPageChange={setPage}
              />
            </div>
          )}
        </div>
      )}

      {tab === 'announcements' && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
          <form
            onSubmit={submitAnnouncement}
            className="space-y-3 rounded-xl border border-slate-200 bg-white p-5 text-xs shadow-sm"
          >
            <h3 className="inline-flex items-center gap-1.5 font-display text-sm font-bold text-[#0B1F4B]">
              <Megaphone className="h-4 w-4 text-[#1E6BFF]" />
              Publish Announcement
            </h3>
            <input
              type="text"
              required
              minLength={3}
              value={annTitle}
              onChange={(e) => setAnnTitle(e.target.value)}
              placeholder="Title"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            <textarea
              rows={3}
              required
              minLength={5}
              value={annMessage}
              onChange={(e) => setAnnMessage(e.target.value)}
              placeholder="Announcement message…"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            <div className="grid grid-cols-2 gap-2">
              <select
                value={annRole}
                onChange={(e) => setAnnRole(e.target.value)}
                className="rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm"
              >
                <option value="ALL">All Roles</option>
                <option value="CUSTOMER">Customers</option>
                <option value="DRIVER">Agents</option>
                <option value="SUPER_ADMIN">Admins</option>
              </select>
              <select
                value={annSeverity}
                onChange={(e) => setAnnSeverity(e.target.value)}
                className="rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm"
              >
                <option value="INFO">INFO</option>
                <option value="WARNING">WARNING</option>
                <option value="CRITICAL">CRITICAL</option>
              </select>
            </div>
            <Button type="submit" size="sm" disabled={busy}>
              {busy ? 'Publishing…' : 'Publish'}
            </Button>
          </form>

          <div className="space-y-3 xl:col-span-2">
            <ApiErrorBanner message={error} onRetry={() => load()} />
            {loading && <LoadingState label="Loading announcements…" />}
            {!loading &&
              result.items.map((a) => (
                <div
                  key={a.id}
                  className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
                >
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <StatusBadge tone={a.severity === 'CRITICAL' ? 'danger' : a.severity === 'WARNING' ? 'warning' : 'info'}>
                        {a.severity}
                      </StatusBadge>
                      <span className="font-semibold text-[#0B1F4B]">{a.title}</span>
                      <StatusBadge tone="neutral">{a.targetRole || 'ALL'}</StatusBadge>
                    </div>
                    <p className="mt-1 text-xs text-slate-600">{a.message}</p>
                    <p className="mt-1 text-[11px] text-slate-400">{formatDateTime(a.createdAt)}</p>
                  </div>
                  <Button variant="outline" size="sm" onClick={() => toggleAnn(a)}>
                    {a.active ? 'Disable' : 'Enable'}
                  </Button>
                </div>
              ))}
          </div>
        </div>
      )}

      {tab === 'broadcast' && (
        <form
          onSubmit={submitBroadcast}
          className="max-w-xl space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
        >
          <h3 className="inline-flex items-center gap-2 font-display text-base font-bold text-[#0B1F4B]">
            <Send className="h-4 w-4 text-[#1E6BFF]" />
            Targeted In-App Notification Broadcast
          </h3>
          <p className="text-xs text-slate-500">
            Creates in-app notification rows for active users in the selected role. Recorded in immutable admin_audit_logs.
          </p>
          <input
            type="text"
            required
            minLength={3}
            value={bcTitle}
            onChange={(e) => setBcTitle(e.target.value)}
            placeholder="Notification title"
            className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
          <textarea
            rows={3}
            required
            minLength={5}
            value={bcBody}
            onChange={(e) => setBcBody(e.target.value)}
            placeholder="Message body…"
            className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
          <div className="grid grid-cols-2 gap-3">
            <select
              value={bcRole}
              onChange={(e) => setBcRole(e.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              <option value="ALL">ALL Active Users</option>
              <option value="CUSTOMER">Customers</option>
              <option value="DRIVER">Delivery Agents</option>
              <option value="SUPER_ADMIN">Super Admins</option>
            </select>
            <select
              value={bcCategory}
              onChange={(e) => setBcCategory(e.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {CATEGORIES.filter((c) => c !== 'ALL').map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </select>
          </div>
          <Button type="submit" size="sm" disabled={busy}>
            <Send className="h-3.5 w-3.5" />
            {busy ? 'Sending…' : 'Send Broadcast'}
          </Button>
        </form>
      )}
    </div>
  );
}
